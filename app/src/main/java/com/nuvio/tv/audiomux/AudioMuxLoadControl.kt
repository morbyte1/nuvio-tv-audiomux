package com.nuvio.tv.audiomux

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl

/**
 * Factory de LoadControl enxuto calibrado para TVs Android/Google TV com ~1 GB RAM
 * (ex.: TCL 43S5K Full HD 60 Hz).
 *
 * Evita buffers gigantes que pressionam o heap e derrubam o app em filmes longos 1080p.
 */
object AudioMuxLoadControl {

    const val MIN_BUFFER_MS = 12_000
    const val MAX_BUFFER_MS = 30_000
    const val BUFFER_FOR_PLAYBACK_MS = 2_500
    const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 4_000
    const val BACK_BUFFER_MS = 1_500
    const val TARGET_BUFFER_BYTES = 24 * 1024 * 1024 // 24 MB

    @OptIn(UnstableApi::class)
    fun build(): LoadControl {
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
