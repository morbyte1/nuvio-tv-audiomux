package com.nuvio.tv.audiomux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMuxTvApiClientTest {

    @Test
    fun `extractHlsTokenFromUrl extrai token de URL HLS e ignora direct`() {
        assertEquals(
            "hls1.xyz99",
            AudioMuxTvApiClient.extractHlsTokenFromUrl("http://192.168.1.50:7000/proxy/hls/hls1.xyz99/master.m3u8")
        )
        assertNull(
            AudioMuxTvApiClient.extractHlsTokenFromUrl("http://192.168.1.50:7000/proxy/direct/abc")
        )
    }

    @Test
    fun `parseCapabilities parseia flags e rejeita payload invalido`() {
        val parsed = AudioMuxTvApiClient.parseCapabilities(
            """
            {
              "ok": true,
              "apiVersion": 1,
              "pairingRequired": true,
              "features": {
                "liveSync": true,
                "autoSync": true,
                "switchAudio": true,
                "audioProfile": true,
                "subtitleNext": true,
                "blockSource": true,
                "profile": true,
                "caches": true,
                "prewarm": false
              }
            }
            """.trimIndent()
        )
        assertNotNull(parsed)
        assertEquals(1, parsed?.apiVersion)
        assertTrue(parsed?.pairingRequired == true)
        assertTrue(parsed?.blockSource == true)
        assertFalse(parsed?.prewarm == true)
        assertNull(AudioMuxTvApiClient.parseCapabilities("""{"ok": false}"""))
    }

    @Test
    fun `parsePlaybackControls e parseDeviceProfile validam estrutura real`() {
        val controls = AudioMuxTvApiClient.parsePlaybackControls(
            """
            {
              "ok": true,
              "canonicalId": "tt1234567",
              "pairFingerprint": "0123456789abcdef",
              "audioOffsetSeconds": 1.75,
              "subtitleOffsetSeconds": -0.5,
              "audioVocalClarityMode": "subtle",
              "audioMultichannelDownmix": "vocal_focus",
              "audioTracks": [
                {"audioKey": "ak1", "label": "Dub 1"},
                {"audioKey": "ak2", "label": "Dub 2"}
              ]
            }
            """.trimIndent()
        )
        requireNotNull(controls)
        assertEquals(1.75, controls.audioOffsetSeconds, 0.001)
        assertEquals(2, controls.audioTracks.size)
        assertEquals("subtle", controls.vocalClarityMode)

        val profile = AudioMuxTvApiClient.parseDeviceProfile(
            """
            {
              "ok": true,
              "profile": {
                "clientId": "tv-sala",
                "allowedResolutions": ["1080p", "720p"],
                "smartPlayEnabled": true,
                "hlsIncludeOriginalTracks": false,
                "hlsAudioDeliveryMode": "demuxed",
                "twoUsersMode": true
              }
            }
            """.trimIndent()
        )
        requireNotNull(profile)
        assertEquals("tv-sala", profile.clientId)
        assertFalse(profile.allows4k)
        assertTrue(profile.twoUsersMode)
    }

    @Test
    fun `parsePairingPoll distingue pending, approved e invalido`() {
        assertEquals(
            AudioMuxTvPairingPoll.Pending,
            AudioMuxTvApiClient.parsePairingPoll("""{"ok": true, "status": "pending"}""")
        )
        val approved = AudioMuxTvApiClient.parsePairingPoll(
            """{"ok": true, "status": "approved", "token": "tok_abc123"}"""
        )
        assertEquals(AudioMuxTvPairingPoll.Approved("tok_abc123"), approved)
        assertNull(AudioMuxTvApiClient.parsePairingPoll("""{"ok": true, "status": "approved", "token": ""}"""))
    }

    @Test
    fun `parseAutoSyncResponse le result offsetSeconds e confidence`() {
        val outcome = AudioMuxTvApiClient.parseAutoSyncResponse(
            """
            {
              "ok": true,
              "mode": "auto",
              "result": {
                "applied": true,
                "offsetSeconds": -1.45,
                "confidence": "high",
                "message": "Sincronizado"
              }
            }
            """.trimIndent()
        )
        requireNotNull(outcome)
        assertTrue(outcome.applied)
        assertEquals(-1.45, outcome.offsetSeconds ?: 0.0, 0.001)
        assertEquals("high", outcome.confidence)

        val legacy = AudioMuxTvApiClient.parseAutoSyncResponse("""{"ok": true, "audioOffsetSeconds": 0.5}""")
        requireNotNull(legacy)
        assertEquals(0.5, legacy.offsetSeconds ?: 0.0, 0.001)
    }
}
