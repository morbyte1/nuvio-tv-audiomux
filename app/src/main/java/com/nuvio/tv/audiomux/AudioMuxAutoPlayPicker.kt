package com.nuvio.tv.audiomux

import com.nuvio.tv.domain.model.Stream

/**
 * Seletor automático do Modo Streaming do AudioMux TV.
 *
 * Ordena candidatos pelo ranking `AudioMuxStreamClassifier` (`CACHE > DIRECT_PTBR > REMUX >
 * BR_FALLBACK > ORIGINAL_SUBBED`, priorizando `1080p` para TCL 43S5K), respeitando fontes
 * ocultadas na sessão e preferindo o mesmo `bingeGroup` dentro da mesma categoria (sem
 * jamais perder um stream em `CACHE`).
 */
object AudioMuxAutoPlayPicker {

    fun orderCandidates(
        streams: List<Stream>,
        hiddenUrls: Set<String> = emptySet()
    ): List<Stream> {
        val visible = if (hiddenUrls.isEmpty()) {
            streams
        } else {
            val normalizedHidden = hiddenUrls.map { it.trim() }.toSet()
            streams.filterNot { stream ->
                val url = stream.url?.trim().orEmpty()
                url.isNotBlank() && normalizedHidden.contains(url)
            }
        }
        return AudioMuxStreamClassifier.classifyAndSortFor1080pTv(visible).map { it.stream }
    }

    fun selectBestStream(
        streams: List<Stream>,
        hiddenUrls: Set<String> = emptySet(),
        preferredBingeGroup: String? = null
    ): Stream? {
        if (streams.isEmpty()) return null
        val normalizedHidden = hiddenUrls.map { it.trim() }.toSet()
        val classified = AudioMuxStreamClassifier.classifyAndSortFor1080pTv(
            streams.filterNot { stream ->
                val url = stream.url?.trim().orEmpty()
                url.isNotBlank() && normalizedHidden.contains(url)
            }
        )
        if (classified.isEmpty()) return null

        val best = classified.first()
        if (best.category == AudioMuxStreamCategory.CACHE) {
            return best.stream
        }

        val targetGroup = preferredBingeGroup?.trim().orEmpty()
        if (targetGroup.isNotEmpty()) {
            val sameCategoryMatch = classified.firstOrNull { item ->
                item.category == best.category &&
                    item.stream.behaviorHints?.bingeGroup?.trim() == targetGroup
            }
            if (sameCategoryMatch != null) {
                return sameCategoryMatch.stream
            }
        }

        return best.stream
    }
}
