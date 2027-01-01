package com.nuvio.tv.audiomux

import android.os.SystemClock
import com.nuvio.tv.domain.model.Stream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI

/**
 * Ponte leve (sem acoplar construtores do PlayerRuntimeController) para comunicar
 * estado de reprodução do AudioMux (progresso real do backend, 503, 404, 410, 502, offline)
 * até a UI do player.
 */
object AudioMuxPlaybackBridge {

    private val healthClient = AudioMuxHealthClient()
    private val statusClient = AudioMuxStatusClient()
    val tvApiClient = AudioMuxTvApiClient()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _statusStage = MutableStateFlow<String?>(null)
    val statusStage: StateFlow<String?> = _statusStage.asStateFlow()

    private val _activeUrl = MutableStateFlow<String?>(null)
    val activeUrl: StateFlow<String?> = _activeUrl.asStateFlow()

    @Volatile
    private var lastBackendStatusAtMs: Long = 0L

    @Volatile
    var lastActiveUrl: String? = null
        private set

    @Volatile
    var activeBufferPreset: AudioMuxBufferPreset = AudioMuxBufferPreset.DEFAULT
        private set

    @Volatile
    private var activeDeviceToken: String = ""

    @Volatile
    private var serverConfigured: Boolean = false

    @Volatile
    private var streamingModeEnabled: Boolean = true

    @Volatile
    private var autoPlayNextEpisode: Boolean = true

    @Volatile
    private var sessionQueue: AudioMuxSessionQueue? = null

    private val hiddenUrls = java.util.Collections.synchronizedSet(LinkedHashSet<String>())

    fun updateBufferPreset(preset: AudioMuxBufferPreset) {
        activeBufferPreset = preset
    }

    fun updateDeviceToken(token: String) {
        activeDeviceToken = token.trim()
    }

    fun deviceTokenOrNull(): String? = activeDeviceToken.takeIf { it.isNotBlank() }

    fun activeHlsToken(): String? = AudioMuxTvApiClient.extractHlsTokenFromUrl(lastActiveUrl)

    fun updateModeFlags(
        isConfigured: Boolean,
        streamingMode: Boolean,
        autoPlayNext: Boolean
    ) {
        serverConfigured = isConfigured
        streamingModeEnabled = streamingMode
        autoPlayNextEpisode = autoPlayNext
    }

    fun isServerConfigured(): Boolean = serverConfigured

    fun isStreamingModeActive(): Boolean = serverConfigured && streamingModeEnabled

    fun isAutoPlayNextEpisodeActive(): Boolean = serverConfigured && autoPlayNextEpisode

    fun nextSourceInOrder(
        fallbackRawStreams: List<Stream>,
        currentUrl: String?
    ): Stream? {
        val fallbackOrdered = AudioMuxAutoPlayPicker.orderCandidates(
            streams = fallbackRawStreams,
            hiddenUrls = hiddenSessionUrlsSnapshot()
        )
        val queue = sessionQueue
        return if (queue != null) {
            queue.nextManualSource(fallbackOrderedStreams = fallbackOrdered, currentUrl = currentUrl)
        } else {
            val local = AudioMuxSessionQueue()
            local.setQueue(fallbackOrdered)
            local.nextManualSource(fallbackOrderedStreams = fallbackOrdered, currentUrl = currentUrl)
        }
    }

    fun bindSessionQueue(queue: AudioMuxSessionQueue) {
        sessionQueue = queue
    }

    fun setOrderedQueue(streams: List<Stream>, selected: Stream? = null) {
        sessionQueue?.setQueue(streams, selected)
    }

    fun hiddenSessionUrlsSnapshot(): Set<String> = synchronized(hiddenUrls) { hiddenUrls.toSet() }

    fun markCurrentFailed() {
        val current = lastActiveUrl?.trim()?.takeIf { it.isNotBlank() } ?: return
        sessionQueue?.markFailed(current)
    }

    fun nextFailoverCandidate(
        maxConsecutiveFailovers: Int = AudioMuxSessionQueue.DEFAULT_MAX_FAILOVERS
    ): Stream? {
        return sessionQueue?.nextFailoverCandidate(maxConsecutiveFailovers)
    }

    fun skipAndHideCurrentForNext(): Stream? {
        val hidden = hideCurrentSourceForSession()
        if (hidden != null) {
            sessionQueue?.hideForSession(hidden)
            sessionQueue?.markPlaying(hidden)
        }
        return sessionQueue?.nextFailoverCandidate()
    }

    fun activeSyncUrl(): String? {
        val origin = extractOrigin(lastActiveUrl) ?: return null
        return "$origin/sync"
    }

    fun activeOriginUrl(): String? = extractOrigin(lastActiveUrl)

    fun activeStatusUrl(): String? = AudioMuxStatusClient.buildStatusUrlFromStreamUrl(lastActiveUrl)

    fun hideCurrentSourceForSession(): String? {
        val current = lastActiveUrl?.trim()?.takeIf { it.isNotBlank() } ?: return null
        hiddenUrls.add(current)
        _statusMessage.value = AudioMuxErrorTranslator.MSG_SKIPPED_SESSION
        return current
    }

    fun isHiddenInSession(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return hiddenUrls.contains(url.trim())
    }

    fun clearHiddenInSession() {
        hiddenUrls.clear()
    }

    suspend fun fetchHealthForActiveServer(): AudioMuxHealthStatus? {
        val origin = extractOrigin(lastActiveUrl) ?: return null
        return healthClient.check(origin)
    }

    /**
     * Consulta o endpoint público `/proxy/hls/:token/status` e atualiza a mensagem de progresso.
     * Retorna `false` apenas quando o servidor não suporta o endpoint (404/405/501) para interromper o polling.
     */
    suspend fun pollBackendStatusOnce(): Boolean {
        val statusUrl = activeStatusUrl() ?: return false
        return when (val result = statusClient.fetchStatus(statusUrl)) {
            is AudioMuxStatusFetchResult.Success -> {
                lastBackendStatusAtMs = SystemClock.elapsedRealtime()
                _statusStage.value = result.status.stage
                _statusMessage.value = result.status.formattedBannerText()
                true
            }
            AudioMuxStatusFetchResult.NotSupported -> false
            AudioMuxStatusFetchResult.TransientError -> true
        }
    }

    fun isAudioMuxStreamUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.contains("/proxy/hls/", ignoreCase = true) ||
            url.contains("/proxy/direct/", ignoreCase = true) ||
            url.contains("/proxy/smart/", ignoreCase = true)
    }

    fun noteStreamStarted(url: String?) {
        if (isAudioMuxStreamUrl(url)) {
            lastActiveUrl = url
            _activeUrl.value = url
            lastBackendStatusAtMs = 0L
            _statusStage.value = null
            _statusMessage.value = AudioMuxErrorTranslator.MSG_OPENING
        } else {
            lastActiveUrl = null
            _activeUrl.value = null
            lastBackendStatusAtMs = 0L
            _statusStage.value = null
            _statusMessage.value = null
        }
    }

    fun notifyOpening() {
        lastBackendStatusAtMs = 0L
        _statusStage.value = null
        _statusMessage.value = AudioMuxErrorTranslator.MSG_OPENING
    }

    fun notifySegmentWait503() {
        val now = SystemClock.elapsedRealtime()
        // Se recebemos um estágio real do backend há menos de 4s, preserva a mensagem detalhada.
        if (lastBackendStatusAtMs != 0L && now - lastBackendStatusAtMs < 4_000L) {
            return
        }
        _statusMessage.value = AudioMuxErrorTranslator.MSG_SEGMENT_WAIT_503
    }

    fun notifyMessage(message: String) {
        _statusMessage.value = message
    }

    fun clear() {
        lastBackendStatusAtMs = 0L
        _statusStage.value = null
        _statusMessage.value = null
    }

    suspend fun diagnoseServerAndTranslate(streamUrl: String?, statusCode: Int): String {
        val origin = extractOrigin(streamUrl ?: lastActiveUrl)
        val online = if (origin != null) {
            healthClient.check(origin).online
        } else {
            null
        }
        val msg = AudioMuxErrorTranslator.translateHttpError(
            statusCode = statusCode,
            requestUrl = streamUrl,
            serverOnline = online
        )
        _statusMessage.value = msg
        return msg
    }

    private fun extractOrigin(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val port = if (uri.port > 0) ":${uri.port}" else ""
        return "$scheme://$host$port"
    }
}
