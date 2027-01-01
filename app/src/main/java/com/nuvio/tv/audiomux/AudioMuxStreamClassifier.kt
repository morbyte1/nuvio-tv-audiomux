package com.nuvio.tv.audiomux

import com.nuvio.tv.domain.model.Stream

/**
 * Categorias exibidas na tela unificada de fontes do AudioMux TV.
 * A ordem do enum reflete a prioridade de reprodução recomendada.
 */
enum class AudioMuxStreamCategory(
    val order: Int,
    val labelPtBr: String,
    val shortBadgePtBr: String
) {
    CACHE(order = 0, labelPtBr = "Em Cache", shortBadgePtBr = "Cache"),
    DIRECT_PTBR(order = 1, labelPtBr = "Direto PT-BR", shortBadgePtBr = "Direto"),
    REMUX(order = 2, labelPtBr = "Remux (Vídeo + Áudio PT-BR)", shortBadgePtBr = "Remux"),
    BR_FALLBACK(order = 3, labelPtBr = "Fallback BR", shortBadgePtBr = "Addon BR"),
    ORIGINAL_SUBBED(order = 4, labelPtBr = "Original + Legenda", shortBadgePtBr = "Legendado"),
    UNKNOWN(order = 5, labelPtBr = "Outras fontes", shortBadgePtBr = "Fonte")
}

data class AudioMuxClassifiedStream(
    val stream: Stream,
    val category: AudioMuxStreamCategory,
    val resolutionHeight: Int?,
    val isRecommendedFor1080pTv: Boolean
)

/**
 * Classifica streams retornados por /stream/:type/:id.json do nuvio-audiomux
 * combinando `behaviorHints.bingeGroup`, URL e fallback seguro em `name`/`title`.
 *
 * Isolado aqui para futura troca pelos metadados estruturados da Fase 6.
 */
object AudioMuxStreamClassifier {

    private val RESOLUTION_REGEX = Regex("\\b(2160p|4k|uhd|1080p|720p|480p)\\b", RegexOption.IGNORE_CASE)

    fun classify(stream: Stream): AudioMuxClassifiedStream {
        val bingeGroup = stream.behaviorHints?.bingeGroup.orEmpty().lowercase()
        val name = stream.name.orEmpty()
        val title = stream.title.orEmpty()
        val description = stream.description.orEmpty()
        val combinedText = "$name\n$title\n$description".lowercase()
        val url = stream.url.orEmpty().lowercase()

        val category = when {
            isCache(bingeGroup, combinedText) -> AudioMuxStreamCategory.CACHE
            isOriginalSubbed(bingeGroup, combinedText) -> AudioMuxStreamCategory.ORIGINAL_SUBBED
            isBrFallback(bingeGroup, combinedText) -> AudioMuxStreamCategory.BR_FALLBACK
            isDirectPtBr(bingeGroup, combinedText, url) -> AudioMuxStreamCategory.DIRECT_PTBR
            isRemux(bingeGroup, combinedText, url) -> AudioMuxStreamCategory.REMUX
            else -> AudioMuxStreamCategory.UNKNOWN
        }

        val resolution = extractResolutionHeight(combinedText, stream.quality)
        val recommended1080p = resolution == 1080 || (resolution == null && category == AudioMuxStreamCategory.CACHE)

        return AudioMuxClassifiedStream(
            stream = stream,
            category = category,
            resolutionHeight = resolution,
            isRecommendedFor1080pTv = recommended1080p
        )
    }

    /**
     * Ordena streams por categoria e, dentro da mesma categoria, prioriza 1080p
     * antes de 4K pesado para a TV TCL 43S5K (Full HD 60 Hz, 1 GB RAM).
     */
    fun classifyAndSortFor1080pTv(streams: List<Stream>): List<AudioMuxClassifiedStream> {
        return streams
            .map(::classify)
            .sortedWith(
                compareBy<AudioMuxClassifiedStream> { it.category.order }
                    .thenBy { resolutionPriority(it.resolutionHeight) }
            )
    }

    private fun isCache(bingeGroup: String, text: String): Boolean {
        return bingeGroup.contains(":cache:") ||
            text.contains("em cache") ||
            text.contains("cache pronto") ||
            text.contains("cache local")
    }

    private fun isOriginalSubbed(bingeGroup: String, text: String): Boolean {
        return bingeGroup == "audiomux:original-subbed" ||
            text.contains("original + legenda") ||
            text.contains("legendado pt-br") ||
            text.contains("🗣️ original")
    }

    private fun isBrFallback(bingeGroup: String, text: String): Boolean {
        return bingeGroup == "audiomux:br-fallback" ||
            text.contains("addon br") ||
            text.contains("fallback br")
    }

    private fun isDirectPtBr(bingeGroup: String, text: String, url: String): Boolean {
        return bingeGroup == "audiomux:direct-ptbr" ||
            text.contains("direto pt-br") ||
            text.contains("• direto") ||
            text.contains("⚡ direto") ||
            url.contains("/proxy/direct/")
    }

    private fun isRemux(bingeGroup: String, text: String, url: String): Boolean {
        return url.contains("/proxy/hls/") ||
            url.contains("/proxy/smart/") ||
            text.contains("smart play") ||
            text.contains("remux") ||
            bingeGroup.startsWith("audiomux:")
    }

    private fun extractResolutionHeight(text: String, explicitQuality: String?): Int? {
        val source = listOfNotNull(explicitQuality, text).joinToString(" ")
        val match = RESOLUTION_REGEX.find(source)?.value?.lowercase() ?: return null
        return when (match) {
            "2160p", "4k", "uhd" -> 2160
            "1080p" -> 1080
            "720p" -> 720
            "480p" -> 480
            else -> null
        }
    }

    private fun resolutionPriority(height: Int?): Int = when (height) {
        1080 -> 0
        720 -> 1
        null -> 2
        480 -> 3
        2160 -> 4
        else -> 5
    }
}
