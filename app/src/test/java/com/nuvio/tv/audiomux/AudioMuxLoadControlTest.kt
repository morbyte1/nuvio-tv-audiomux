package com.nuvio.tv.audiomux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMuxLoadControlTest {

    @Test
    fun `presets possuem valores exatos e invariantes de seguranca HLS`() {
        assertEquals(50_000, AudioMuxBufferPreset.BALANCED.minBufferMs)
        assertEquals(90_000, AudioMuxBufferPreset.BALANCED.maxBufferMs)
        assertEquals(10_000, AudioMuxBufferPreset.BALANCED.bufferForPlaybackMs)
        assertEquals(16_000, AudioMuxBufferPreset.BALANCED.bufferForPlaybackAfterRebufferMs)
        assertEquals(2_000, AudioMuxBufferPreset.BALANCED.backBufferMs)
        assertEquals(64 * 1024 * 1024, AudioMuxBufferPreset.BALANCED.targetBufferBytes)

        assertEquals(65_000, AudioMuxBufferPreset.HIGH.minBufferMs)
        assertEquals(110_000, AudioMuxBufferPreset.HIGH.maxBufferMs)
        assertEquals(12_000, AudioMuxBufferPreset.HIGH.bufferForPlaybackMs)
        assertEquals(20_000, AudioMuxBufferPreset.HIGH.bufferForPlaybackAfterRebufferMs)
        assertEquals(80 * 1024 * 1024, AudioMuxBufferPreset.HIGH.targetBufferBytes)

        assertEquals(80_000, AudioMuxBufferPreset.MAX.minBufferMs)
        assertEquals(130_000, AudioMuxBufferPreset.MAX.maxBufferMs)
        assertEquals(14_000, AudioMuxBufferPreset.MAX.bufferForPlaybackMs)
        assertEquals(24_000, AudioMuxBufferPreset.MAX.bufferForPlaybackAfterRebufferMs)
        assertEquals(104 * 1024 * 1024, AudioMuxBufferPreset.MAX.targetBufferBytes)

        AudioMuxBufferPreset.entries.forEach { preset ->
            assertTrue("playback deve ser >= 10s (absorver picos de Wi-Fi)", preset.bufferForPlaybackMs >= 10_000)
            assertTrue("rebuffer deve ser >= 16s (evitar loop de rebuffer)", preset.bufferForPlaybackAfterRebufferMs >= 16_000)
            assertTrue("rebuffer deve ser >= playback", preset.bufferForPlaybackAfterRebufferMs >= preset.bufferForPlaybackMs)
            assertTrue("min deve ser < max", preset.minBufferMs < preset.maxBufferMs)
            assertTrue("target bytes deve ser >= 64 MB", preset.targetBufferBytes >= 64 * 1024 * 1024)
        }
    }

    @Test
    fun `constantes default do AudioMuxLoadControl apontam para BALANCED`() {
        assertEquals(AudioMuxBufferPreset.BALANCED.minBufferMs, AudioMuxLoadControl.MIN_BUFFER_MS)
        assertEquals(AudioMuxBufferPreset.BALANCED.maxBufferMs, AudioMuxLoadControl.MAX_BUFFER_MS)
        assertEquals(AudioMuxBufferPreset.BALANCED.bufferForPlaybackMs, AudioMuxLoadControl.BUFFER_FOR_PLAYBACK_MS)
        assertEquals(
            AudioMuxBufferPreset.BALANCED.bufferForPlaybackAfterRebufferMs,
            AudioMuxLoadControl.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
        )
        assertEquals(AudioMuxBufferPreset.BALANCED.backBufferMs, AudioMuxLoadControl.BACK_BUFFER_MS)
        assertEquals(AudioMuxBufferPreset.BALANCED.targetBufferBytes, AudioMuxLoadControl.TARGET_BUFFER_BYTES)
    }

    @Test
    fun `fromKey faz parse case-insensitive com fallback seguro para BALANCED`() {
        assertEquals(AudioMuxBufferPreset.BALANCED, AudioMuxBufferPreset.fromKey("balanced"))
        assertEquals(AudioMuxBufferPreset.HIGH, AudioMuxBufferPreset.fromKey(" HIGH "))
        assertEquals(AudioMuxBufferPreset.MAX, AudioMuxBufferPreset.fromKey("max"))
        assertEquals(AudioMuxBufferPreset.BALANCED, AudioMuxBufferPreset.fromKey("invalido"))
        assertEquals(AudioMuxBufferPreset.BALANCED, AudioMuxBufferPreset.fromKey(null))
        assertEquals(AudioMuxBufferPreset.BALANCED, AudioMuxBufferPreset.fromKey(""))
    }

    @Test
    fun `describePreset inclui janela e memoria reais`() {
        val desc = AudioMuxLoadControl.describePreset(AudioMuxBufferPreset.HIGH)
        assertTrue(desc.contains("65s-110s"))
        assertTrue(desc.contains("80MB"))
        assertTrue(desc.contains("12000ms"))
    }
}
