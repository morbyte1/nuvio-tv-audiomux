package com.nuvio.tv.audiomux

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioMuxConfigTest {

    @Test
    fun `AudioMuxConfig padrao usa preset BALANCED e Modo Streaming ativo`() {
        val config = AudioMuxConfig()
        assertEquals(AudioMuxBufferPreset.BALANCED, config.bufferPreset)
        assertEquals(true, config.streamingModeEnabled)
        assertEquals(true, config.autoPlayNextEpisode)
    }

    @Test
    fun `AudioMuxConfig preserva preset escolhido e normaliza URLs`() {
        val config = AudioMuxConfig(
            serverUrl = AudioMuxConfig.normalizeServerUrl("192.168.1.50:7000/manifest.json"),
            bufferPreset = AudioMuxBufferPreset.fromKey("HIGH")
        )
        assertEquals("http://192.168.1.50:7000", config.serverUrl)
        assertEquals(AudioMuxBufferPreset.HIGH, config.bufferPreset)
    }

    @Test
    fun `AudioMuxBufferPreset fallback para chave desconhecida retorna BALANCED`() {
        assertEquals(AudioMuxBufferPreset.BALANCED, AudioMuxBufferPreset.fromKey("desconhecido"))
        assertEquals(AudioMuxBufferPreset.BALANCED, AudioMuxBufferPreset.fromKey("   "))
        assertEquals(AudioMuxBufferPreset.BALANCED, AudioMuxBufferPreset.fromKey(null))
    }
}
