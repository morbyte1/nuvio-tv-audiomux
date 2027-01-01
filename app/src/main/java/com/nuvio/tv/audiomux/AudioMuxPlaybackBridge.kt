package com.nuvio.tv.audiomux

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI

/**
 * Ponte leve (sem acoplar construtores do PlayerRuntimeController) para comunicar
 * estado de reprodução do AudioMux (503, 404, 410, 502, offline) até a UI do player.
 */
object AudioMuxPlaybackBridge {

    private val healthClient = AudioMuxHealthClient()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    @Volatile
    var lastActiveUrl: String? = null
        private set

    private val hiddenUrls = java.util.Collections.synchronizedSet(LinkedHashSet<String>())

    fun activeSyncUrl(): String? {
        val origin = extractOrigin(lastActiveUrl) ?: return null
        return "$origin/sync"
    }

    fun activeOriginUrl(): String? = extractOrigin(lastActiveUrl)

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

    fun isAudioMuxStreamUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.contains("/proxy/hls/", ignoreCase = true) ||
            url.contains("/proxy/direct/", ignoreCase = true) ||
            url.contains("/proxy/smart/", ignoreCase = true)
    }

    fun noteStreamStarted(url: String?) {
        if (isAudioMuxStreamUrl(url)) {
            lastActiveUrl = url
            _statusMessage.value = AudioMuxErrorTranslator.MSG_OPENING
        } else {
            lastActiveUrl = null
            _statusMessage.value = null
        }
    }

    fun notifyOpening() {
        _statusMessage.value = AudioMuxErrorTranslator.MSG_OPENING
    }

    fun notifySegmentWait503() {
        _statusMessage.value = AudioMuxErrorTranslator.MSG_SEGMENT_WAIT_503
    }

    fun notifyMessage(message: String) {
        _statusMessage.value = message
    }

    fun clear() {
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
