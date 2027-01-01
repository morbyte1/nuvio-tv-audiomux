package com.nuvio.tv.audiomux

import com.nuvio.tv.BuildConfig

data class AudioMuxIntegrationItem(
    val id: String,
    val labelPtBr: String,
    val active: Boolean
)

/**
 * Diagnóstico seguro (somente presença booleana, nunca valores) das chaves de
 * infraestrutura essenciais e MDBList empacotadas no APK via `local.properties`.
 */
object AudioMuxIntegrationsStatus {

    fun fromRawValues(
        tmdbApiKey: String?,
        imdbEpisodeRatingsUrl: String?,
        introDbApiUrl: String?,
        tvdbApiKey: String?,
        trailerApiUrl: String?,
        mdblistClientId: String?
    ): List<AudioMuxIntegrationItem> = listOf(
        AudioMuxIntegrationItem(id = "tmdb", labelPtBr = "TMDB", active = !tmdbApiKey.isNullOrBlank()),
        AudioMuxIntegrationItem(
            id = "imdb_episodes",
            labelPtBr = "IMDb episódios",
            active = !imdbEpisodeRatingsUrl.isNullOrBlank()
        ),
        AudioMuxIntegrationItem(id = "introdb", labelPtBr = "IntroDB", active = !introDbApiUrl.isNullOrBlank()),
        AudioMuxIntegrationItem(id = "tvdb", labelPtBr = "TVDB", active = !tvdbApiKey.isNullOrBlank()),
        AudioMuxIntegrationItem(id = "trailer_api", labelPtBr = "Trailers API", active = !trailerApiUrl.isNullOrBlank()),
        AudioMuxIntegrationItem(id = "mdblist", labelPtBr = "MDBList OAuth", active = !mdblistClientId.isNullOrBlank())
    )

    fun fromBuildConfig(): List<AudioMuxIntegrationItem> = fromRawValues(
        tmdbApiKey = BuildConfig.TMDB_API_KEY,
        imdbEpisodeRatingsUrl = BuildConfig.IMDB_RATINGS_API_BASE_URL,
        introDbApiUrl = BuildConfig.INTRODB_API_URL,
        tvdbApiKey = BuildConfig.TVDB_API_KEY,
        trailerApiUrl = BuildConfig.TRAILER_API_URL,
        mdblistClientId = BuildConfig.MDBLIST_CLIENT_ID
    )

    fun summarizePtBr(items: List<AudioMuxIntegrationItem>): String {
        val activeCount = items.count { it.active }
        val details = items.joinToString(" • ") { item ->
            "${item.labelPtBr}: ${if (item.active) "Ativo" else "Ausente"}"
        }
        return "Integrações no build ($activeCount/${items.size}): $details"
    }
}
