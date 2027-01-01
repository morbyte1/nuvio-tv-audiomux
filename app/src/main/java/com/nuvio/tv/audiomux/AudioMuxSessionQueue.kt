package com.nuvio.tv.audiomux

import com.nuvio.tv.domain.model.Stream
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mantém a fila ordenada de streams do título atual e as fontes ocultadas
 * durante a sessão (preparado para failover automático na Fase 3 e
 * "Pular e ocultar nesta sessão" na Fase 4).
 */
@Singleton
class AudioMuxSessionQueue @Inject constructor() {

    private val hiddenUrls = Collections.synchronizedSet(LinkedHashSet<String>())
    private val failedUrls = Collections.synchronizedSet(LinkedHashSet<String>())

    @Volatile
    private var orderedStreams: List<Stream> = emptyList()

    @Volatile
    private var currentStreamUrl: String? = null

    @Volatile
    private var autoFailoverCount: Int = 0

    fun setQueue(streams: List<Stream>, selected: Stream? = null) {
        orderedStreams = streams
        currentStreamUrl = selected?.url
        if (selected != null) {
            autoFailoverCount = 0
        }
    }

    fun markPlaying(url: String?) {
        currentStreamUrl = url
    }

    fun resetFailoverCounter() {
        autoFailoverCount = 0
    }

    fun hideForSession(url: String?) {
        if (!url.isNullOrBlank()) {
            hiddenUrls.add(url.trim())
        }
    }

    fun markFailed(url: String?) {
        if (!url.isNullOrBlank()) {
            failedUrls.add(url.trim())
        }
    }

    fun isHidden(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim()
        return hiddenUrls.contains(trimmed) || AudioMuxPlaybackBridge.isHiddenInSession(trimmed)
    }

    fun filterVisible(streams: List<Stream>): List<Stream> {
        return streams.filterNot { isHidden(it.url) }
    }

    /**
     * Retorna a próxima fonte disponível para failover (respeitando teto de tentativas).
     */
    fun nextFailoverCandidate(maxConsecutiveFailovers: Int = DEFAULT_MAX_FAILOVERS): Stream? {
        if (autoFailoverCount >= maxConsecutiveFailovers) return null
        val current = currentStreamUrl?.trim()
        val candidate = orderedStreams.firstOrNull { stream ->
            val candidateUrl = stream.url?.trim().orEmpty()
            candidateUrl.isNotBlank() &&
                candidateUrl != current &&
                !isHidden(candidateUrl) &&
                !failedUrls.contains(candidateUrl)
        } ?: return null

        autoFailoverCount++
        currentStreamUrl = candidate.url
        return candidate
    }

    /**
     * Retorna a próxima fonte visível seguindo exatamente a ordem da lista a partir da fonte atual.
     * Uso manual no player: não tem limite de 3 tentativas e volta ao topo ao chegar no fim.
     */
    fun nextManualSource(
        fallbackOrderedStreams: List<Stream> = emptyList(),
        currentUrl: String? = currentStreamUrl
    ): Stream? {
        val queue = if (orderedStreams.isNotEmpty()) orderedStreams else fallbackOrderedStreams
        if (queue.isEmpty()) return null
        val visible = queue.filter { stream ->
            val url = stream.url?.trim().orEmpty()
            url.isNotBlank() && !isHidden(url)
        }
        if (visible.isEmpty()) return null

        val target = currentUrl?.trim()
        val next = if (target.isNullOrBlank()) {
            visible.first()
        } else {
            val currentIdx = visible.indexOfFirst { it.url?.trim() == target }
            when {
                currentIdx < 0 -> visible.first()
                currentIdx + 1 < visible.size -> visible[currentIdx + 1]
                visible.size > 1 -> visible.first()
                else -> return null
            }
        }
        currentStreamUrl = next.url
        return next
    }

    fun clearSession() {
        hiddenUrls.clear()
        failedUrls.clear()
        orderedStreams = emptyList()
        currentStreamUrl = null
        autoFailoverCount = 0
    }

    companion object {
        const val DEFAULT_MAX_FAILOVERS = 3
    }
}
