package com.nuvio.tv.audiomux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMuxIntegrationsStatusTest {

    @Test
    fun `fromRawValues classifica ativos e ausentes sem vazar valores de chave`() {
        val secretTmdb = "SUPER_SECRET_TMDB_VALUE_123"
        val secretMdblist = "SUPER_SECRET_MDBLIST_456"
        val items = AudioMuxIntegrationsStatus.fromRawValues(
            tmdbApiKey = secretTmdb,
            imdbEpisodeRatingsUrl = "https://ratings.example.com/",
            introDbApiUrl = "",
            tvdbApiKey = "   ",
            trailerApiUrl = null,
            mdblistClientId = secretMdblist
        )

        assertEquals(6, items.size)
        assertEquals(3, items.count { it.active })
        assertTrue(items.first { it.id == "tmdb" }.active)
        assertTrue(items.first { it.id == "imdb_episodes" }.active)
        assertFalse(items.first { it.id == "introdb" }.active)
        assertFalse(items.first { it.id == "tvdb" }.active)
        assertFalse(items.first { it.id == "trailer_api" }.active)
        assertTrue(items.first { it.id == "mdblist" }.active)

        val summary = AudioMuxIntegrationsStatus.summarizePtBr(items)
        assertTrue(summary.contains("(3/6)"))
        assertTrue(summary.contains("TMDB: Ativo"))
        assertTrue(summary.contains("IntroDB: Ausente"))
        assertFalse("resumo nunca deve vazar chave TMDB", summary.contains(secretTmdb))
        assertFalse("resumo nunca deve vazar clientId MDBList", summary.contains(secretMdblist))
    }

    @Test
    fun `fromRawValues reporta 0 de 6 quando build esta sem local properties`() {
        val items = AudioMuxIntegrationsStatus.fromRawValues(
            tmdbApiKey = "",
            imdbEpisodeRatingsUrl = "",
            introDbApiUrl = "",
            tvdbApiKey = "",
            trailerApiUrl = "",
            mdblistClientId = ""
        )
        val summary = AudioMuxIntegrationsStatus.summarizePtBr(items)
        assertEquals(0, items.count { it.active })
        assertTrue(summary.contains("(0/6)"))
    }
}
