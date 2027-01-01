package com.nuvio.tv.audiomux

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl

/**
 * Factory de LoadControl calibrado para estabilidade em TVs Android/Google TV com ~1 GB RAM
 * (ex.: TCL 43S5K Full HD 60 Hz) reproduzindo HLS do AudioMux (segmentos de 4s).
 *
 * Mantém buffer inicial (>1 segmento) e pós-rebuffer (2 segmentos completos) para evitar
 * ciclos de micro-rebuffer e dessincronização inicial, sem pressionar o heap em filmes longos.
 */
object AudioMuxLoadControl {

    const val MIN_BUFFER_MS = 16_000
    const val MAX_BUFFER_MS = 32_000
    const val BUFFER_FOR_PLAYBACK_MS = 4_500
    const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 8_000
    const val BACK_BUFFER_MS = 2_000
    const val TARGET_BUFFER_BYTES = 28 * 1024 * 1024 // 28 MB

    @OptIn(UnstableApi::class)
    fun build(): DefaultLoadControl {
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                MIN_BUFFER_MS,
                MAX_BUFFER_MS,
                BUFFER_FOR_PLAYBACK_MS,
                BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
            )
            .setBackBuffer(BACK_BUFFER_MS, /* retainBackBufferFromKeyframe = */ false)
            .setTargetBufferBytes(TARGET_BUFFER_BYTES)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }
}
