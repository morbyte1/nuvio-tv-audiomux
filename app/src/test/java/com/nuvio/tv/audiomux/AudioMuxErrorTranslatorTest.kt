package com.nuvio.tv.audiomux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AudioMuxErrorTranslatorTest {

    private val hlsUrl = "http://192.168.1.50:7000/proxy/hls/tok1/vseg_00010.m4s"
    private val directUrl = "http://192.168.1.50:7000/proxy/direct/tok1"

    @Test
    fun `translatePlaybackError preserva codigos HTTP especificos`() {
        assertEquals(
            AudioMuxErrorTranslator.MSG_SEGMENT_WAIT_503,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = 503,
                isNetworkConnectError = false,
                isSeekInProgress = false,
                requestUrl = hlsUrl,
                serverOnline = true
            )
        )
        assertEquals(
            AudioMuxErrorTranslator.MSG_SESSION_EXPIRED_404,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = 404,
                isNetworkConnectError = false,
                isSeekInProgress = false,
                requestUrl = hlsUrl,
                serverOnline = true
            )
        )
        assertEquals(
            AudioMuxErrorTranslator.MSG_SOURCE_BLOCKED_410,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = 410,
                isNetworkConnectError = false,
                isSeekInProgress = false,
                requestUrl = hlsUrl,
                serverOnline = true
            )
        )
    }

    @Test
    fun `translatePlaybackError nao culpa servidor offline em 502 ou 504 HLS quando online ou com atividade recente`() {
        assertEquals(
            AudioMuxErrorTranslator.MSG_SEEK_RECOVERING,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = 502,
                isNetworkConnectError = false,
                isSeekInProgress = true,
                requestUrl = hlsUrl,
                serverOnline = null,
                hadRecentServerActivity = false
            )
        )
        assertEquals(
            AudioMuxErrorTranslator.MSG_SEEK_RECOVERING,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = 504,
                isNetworkConnectError = false,
                isSeekInProgress = true,
                requestUrl = hlsUrl,
                serverOnline = false,
                hadRecentServerActivity = true
            )
        )
        assertEquals(
            AudioMuxErrorTranslator.MSG_SOURCE_FAILED_NEXT,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = 502,
                isNetworkConnectError = false,
                isSeekInProgress = false,
                requestUrl = hlsUrl,
                serverOnline = true,
                hadRecentServerActivity = false
            )
        )
        assertEquals(
            AudioMuxErrorTranslator.MSG_SOURCE_FAILED_NEXT,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = 504,
                isNetworkConnectError = false,
                isSeekInProgress = false,
                requestUrl = hlsUrl,
                serverOnline = false,
                hadRecentServerActivity = true
            )
        )
    }

    @Test
    fun `translatePlaybackError reporta offline em 502 ou 504 apenas quando offline confirmado e sem atividade recente`() {
        assertEquals(
            AudioMuxErrorTranslator.MSG_SERVER_OFFLINE,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = 502,
                isNetworkConnectError = false,
                isSeekInProgress = false,
                requestUrl = hlsUrl,
                serverOnline = false,
                hadRecentServerActivity = false
            )
        )
        assertEquals(
            AudioMuxErrorTranslator.MSG_SERVER_OFFLINE,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = 504,
                isNetworkConnectError = false,
                isSeekInProgress = true,
                requestUrl = hlsUrl,
                serverOnline = false,
                hadRecentServerActivity = false
            )
        )
        assertEquals(
            AudioMuxErrorTranslator.MSG_SERVER_OFFLINE,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = 502,
                isNetworkConnectError = false,
                isSeekInProgress = false,
                requestUrl = directUrl,
                serverOnline = false,
                hadRecentServerActivity = true
            )
        )
    }

    @Test
    fun `translatePlaybackError sem httpCode distingue seek, offline confirmado e falhas internas`() {
        // Seek em andamento com servidor não confirmado offline
        assertEquals(
            AudioMuxErrorTranslator.MSG_SEEK_RECOVERING,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = null,
                isNetworkConnectError = false,
                isSeekInProgress = true,
                requestUrl = hlsUrl,
                serverOnline = null,
                hadRecentServerActivity = false
            )
        )
        assertEquals(
            AudioMuxErrorTranslator.MSG_SEEK_RECOVERING,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = null,
                isNetworkConnectError = true,
                isSeekInProgress = true,
                requestUrl = hlsUrl,
                serverOnline = false,
                hadRecentServerActivity = true
            )
        )

        // Erro de conexão real + offline confirmado + sem atividade recente -> offline
        assertEquals(
            AudioMuxErrorTranslator.MSG_SERVER_OFFLINE,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = null,
                isNetworkConnectError = true,
                isSeekInProgress = false,
                requestUrl = hlsUrl,
                serverOnline = false,
                hadRecentServerActivity = false
            )
        )

        // Erro de conexão mas com atividade recente -> NÃO diz servidor offline
        val withActivity = AudioMuxErrorTranslator.translatePlaybackError(
            httpCode = null,
            isNetworkConnectError = true,
            isSeekInProgress = false,
            requestUrl = hlsUrl,
            serverOnline = false,
            hadRecentServerActivity = true
        )
        assertEquals(AudioMuxErrorTranslator.MSG_SOURCE_FAILED_NEXT, withActivity)
        assertNotEquals(AudioMuxErrorTranslator.MSG_SERVER_OFFLINE, withActivity)

        // Timeout / EOF / codec / parser (isNetworkConnectError = false) mesmo com serverOnline = false
        assertEquals(
            AudioMuxErrorTranslator.MSG_SOURCE_FAILED_NEXT,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = null,
                isNetworkConnectError = false,
                isSeekInProgress = false,
                requestUrl = hlsUrl,
                serverOnline = false,
                hadRecentServerActivity = false
            )
        )

        // Erro de conexão com serverOnline ainda desconhecido (null) -> não assume offline
        assertEquals(
            AudioMuxErrorTranslator.MSG_SOURCE_FAILED_NEXT,
            AudioMuxErrorTranslator.translatePlaybackError(
                httpCode = null,
                isNetworkConnectError = true,
                isSeekInProgress = false,
                requestUrl = hlsUrl,
                serverOnline = null,
                hadRecentServerActivity = false
            )
        )
    }
}
