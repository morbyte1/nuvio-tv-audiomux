package com.nuvio.tv.audiomux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMuxLoadErrorHandlingPolicyTest {

    @Test
    fun `constantes de teto e quiet reset acomodam Pre-Sync e espera de 20s do servidor`() {
        assertEquals(65_000L, AudioMuxLoadErrorHandlingPolicy.DEFAULT_START_CEILING_MS)
        assertEquals(75_000L, AudioMuxLoadErrorHandlingPolicy.DEFAULT_PLAYING_CEILING_MS)
        assertEquals(35_000L, AudioMuxLoadErrorHandlingPolicy.STREAK_QUIET_RESET_MS)
        assertTrue(AudioMuxLoadErrorHandlingPolicy.STREAK_QUIET_RESET_MS > 20_000L)
    }

    @Test
    fun `isWithinRetryStreak respeita quietResetMs e ceilingMs`() {
        assertFalse(
            AudioMuxLoadErrorHandlingPolicy.isWithinRetryStreak(
                lastHitMs = 0L,
                streakStartMs = 0L,
                nowMs = 10_000L,
                ceilingMs = 65_000L
            )
        )

        // Dentro do quiet reset (35s) e dentro do ceiling (65s)
        assertTrue(
            AudioMuxLoadErrorHandlingPolicy.isWithinRetryStreak(
                lastHitMs = 10_000L,
                streakStartMs = 5_000L,
                nowMs = 45_000L,
                ceilingMs = 65_000L
            )
        )

        // Fora do quiet reset (35s + 1ms)
        assertFalse(
            AudioMuxLoadErrorHandlingPolicy.isWithinRetryStreak(
                lastHitMs = 10_000L,
                streakStartMs = 5_000L,
                nowMs = 45_001L,
                ceilingMs = 65_000L
            )
        )

        // Dentro do quiet reset, mas acima do ceiling
        assertFalse(
            AudioMuxLoadErrorHandlingPolicy.isWithinRetryStreak(
                lastHitMs = 60_000L,
                streakStartMs = 5_000L,
                nowMs = 70_001L,
                ceilingMs = 65_000L
            )
        )

        // Exatamente no limite do ceiling
        assertTrue(
            AudioMuxLoadErrorHandlingPolicy.isWithinRetryStreak(
                lastHitMs = 60_000L,
                streakStartMs = 5_000L,
                nowMs = 70_000L,
                ceilingMs = 65_000L
            )
        )

        // quietResetMs customizado
        assertFalse(
            AudioMuxLoadErrorHandlingPolicy.isWithinRetryStreak(
                lastHitMs = 10_000L,
                streakStartMs = 10_000L,
                nowMs = 20_001L,
                ceilingMs = 65_000L,
                quietResetMs = 10_000L
            )
        )
    }

    @Test
    fun `computeUpdatedStreakStartMs reinicia apenas sem streak ativa ou apos quiet period`() {
        // Sem hit anterior
        assertEquals(
            12_000L,
            AudioMuxLoadErrorHandlingPolicy.computeUpdatedStreakStartMs(
                lastHitMs = 0L,
                currentStreakStartMs = 0L,
                nowMs = 12_000L
            )
        )

        // Mantém streak durante espera de 25s (menor que 35s)
        assertEquals(
            10_000L,
            AudioMuxLoadErrorHandlingPolicy.computeUpdatedStreakStartMs(
                lastHitMs = 15_000L,
                currentStreakStartMs = 10_000L,
                nowMs = 40_000L
            )
        )

        // No limite exato de 35s mantém streak
        assertEquals(
            10_000L,
            AudioMuxLoadErrorHandlingPolicy.computeUpdatedStreakStartMs(
                lastHitMs = 15_000L,
                currentStreakStartMs = 10_000L,
                nowMs = 50_000L
            )
        )

        // Após 35s reinicia streak
        assertEquals(
            50_001L,
            AudioMuxLoadErrorHandlingPolicy.computeUpdatedStreakStartMs(
                lastHitMs = 15_000L,
                currentStreakStartMs = 10_000L,
                nowMs = 50_001L
            )
        )
    }

    @Test
    fun `computeTransientHttpRetryDelayMs tenta uma vez em 502 e 504 de proxy hls`() {
        val hlsUrl = "http://192.168.1.50:7000/proxy/hls/abc123/vseg_00001.m4s"
        val directUrl = "http://192.168.1.50:7000/proxy/direct/abc123"

        assertEquals(
            1_500L,
            AudioMuxLoadErrorHandlingPolicy.computeTransientHttpRetryDelayMs(502, 1, hlsUrl)
        )
        assertEquals(
            1_500L,
            AudioMuxLoadErrorHandlingPolicy.computeTransientHttpRetryDelayMs(504, 1, hlsUrl)
        )
        assertNull(
            AudioMuxLoadErrorHandlingPolicy.computeTransientHttpRetryDelayMs(502, 2, hlsUrl)
        )
        assertNull(
            AudioMuxLoadErrorHandlingPolicy.computeTransientHttpRetryDelayMs(504, 2, hlsUrl)
        )
        assertNull(
            AudioMuxLoadErrorHandlingPolicy.computeTransientHttpRetryDelayMs(502, 0, hlsUrl)
        )
        assertNull(
            AudioMuxLoadErrorHandlingPolicy.computeTransientHttpRetryDelayMs(502, 1, directUrl)
        )
        assertNull(
            AudioMuxLoadErrorHandlingPolicy.computeTransientHttpRetryDelayMs(503, 1, hlsUrl)
        )
        assertNull(
            AudioMuxLoadErrorHandlingPolicy.computeTransientHttpRetryDelayMs(404, 1, hlsUrl)
        )
        assertNull(
            AudioMuxLoadErrorHandlingPolicy.computeTransientHttpRetryDelayMs(410, 1, hlsUrl)
        )
    }

    @Test
    fun `computeDelayMs mantem compatibilidade com Retry-After e backoff`() {
        assertEquals(1_000L, AudioMuxLoadErrorHandlingPolicy.computeDelayMs(1, 1_000L, 5_000L))
        assertEquals(250L, AudioMuxLoadErrorHandlingPolicy.computeDelayMs(1, 0L, 5_000L))
        assertEquals(5_000L, AudioMuxLoadErrorHandlingPolicy.computeDelayMs(1, 12_000L, 5_000L))
        assertEquals(3_000L, AudioMuxLoadErrorHandlingPolicy.computeDelayMs(3, null, 5_000L))
        assertEquals(5_000L, AudioMuxLoadErrorHandlingPolicy.computeDelayMs(8, null, 5_000L))
    }
}
