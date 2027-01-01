package com.nuvio.tv.audiomux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMuxStatusClientTest {

    @Test
    fun `buildStatusUrlFromStreamUrl deriva endpoint status a partir de master smart ou segmento`() {
        assertEquals(
            "http://192.168.1.50:7000/proxy/hls/abc123/status",
            AudioMuxStatusClient.buildStatusUrlFromStreamUrl("http://192.168.1.50:7000/proxy/hls/abc123/master.m3u8")
        )
        assertEquals(
            "https://tv.tailnet.ts.net/audiomux/proxy/hls/hls1.xyz/status",
            AudioMuxStatusClient.buildStatusUrlFromStreamUrl("https://tv.tailnet.ts.net/audiomux/proxy/hls/hls1.xyz/vseg_00001.m4s")
        )
        assertEquals(
            "http://192.168.1.50:7000/proxy/smart/smt987/status",
            AudioMuxStatusClient.buildStatusUrlFromStreamUrl("http://192.168.1.50:7000/proxy/smart/smt987")
        )
        assertNull(
            AudioMuxStatusClient.buildStatusUrlFromStreamUrl("http://192.168.1.50:7000/proxy/direct/abc123")
        )
    }

    @Test
    fun `parseJson exibe apenas uma mensagem limpa sem ponto nem reticencias`() {
        val parsed = AudioMuxStatusClient.parseJson(
            """
            {
              "ok": true,
              "stage": "generating_segments",
              "message": "Preparando vídeo para reprodução...",
              "detail": "2 segmento(s) prontos",
              "bufferedSegments": 2,
              "totalSegments": 400,
              "cached": false,
              "firstSegmentServed": false
            }
            """.trimIndent()
        )
        requireNotNull(parsed)
        assertEquals("generating_segments", parsed.stage)
        assertEquals(
            "Preparando vídeo para reprodução",
            parsed.formattedBannerText()
        )
        assertEquals(2, parsed.bufferedSegments)
        assertEquals(400, parsed.totalSegments)
    }

    @Test
    fun `AudioMuxLoadControl mantem buffer inicial acima de 4s e alvo BALANCED em 52MB`() {
        assertTrue(AudioMuxLoadControl.BUFFER_FOR_PLAYBACK_MS > 4_000)
        assertTrue(AudioMuxLoadControl.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS >= 8_000)
        assertEquals(AudioMuxBufferPreset.BALANCED.targetBufferBytes, AudioMuxLoadControl.TARGET_BUFFER_BYTES)
        assertTrue(AudioMuxLoadControl.TARGET_BUFFER_BYTES <= 56 * 1024 * 1024)
    }
}
