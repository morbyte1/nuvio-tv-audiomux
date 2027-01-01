package com.nuvio.tv.audiomux

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl

/**
 * Presets de buffer calibrados para reprodução HLS do AudioMux (segmentos de 4s)
 * em TVs Android/Google TV (ex.: TCL 43S5K Full HD 60 Hz, ~1–1,5 GB RAM).
 *
 * Nota: no Media3 `DefaultLoadControl`, `prioritizeTimeOverSizeThresholds = true`
 * ignora `targetBufferBytes` apenas abaixo de `minBufferMs`. Por isso os presets
 * elevam tanto `minBufferMs`/`maxBufferMs` quanto `targetBufferBytes` para superar
 * o gargalo anterior (~16–20s com 28 MB em 1080p 10–15 Mbps).
 */
enum class AudioMuxBufferPreset(
    val key: String,
    val labelPtBr: String,
    val summaryPtBr: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val backBufferMs: Int,
    val targetBufferBytes: Int
) {
    BALANCED(
        key = "balanced",
        labelPtBr = "Equilibrado (64 MB)",
        summaryPtBr = "50s–90s • início 10s • recomendado para TCL 43S5K",
        minBufferMs = AudioMuxLoadControl.MIN_BUFFER_MS,
        maxBufferMs = AudioMuxLoadControl.MAX_BUFFER_MS,
        bufferForPlaybackMs = AudioMuxLoadControl.BUFFER_FOR_PLAYBACK_MS,
        bufferForPlaybackAfterRebufferMs = AudioMuxLoadControl.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
        backBufferMs = AudioMuxLoadControl.BACK_BUFFER_MS,
        targetBufferBytes = AudioMuxLoadControl.TARGET_BUFFER_BYTES
    ),
    HIGH(
        key = "high",
        labelPtBr = "Alto (80 MB)",
        summaryPtBr = "65s–110s • início 12s • maior uso de memória",
        minBufferMs = 65_000,
        maxBufferMs = 110_000,
        bufferForPlaybackMs = 12_000,
        bufferForPlaybackAfterRebufferMs = 20_000,
        backBufferMs = AudioMuxLoadControl.BACK_BUFFER_MS,
        targetBufferBytes = 80 * 1024 * 1024
    ),
    MAX(
        key = "max",
        labelPtBr = "Máximo (104 MB)",
        summaryPtBr = "80s–130s • início 14s • pode pressionar RAM em 1 GB",
        minBufferMs = 80_000,
        maxBufferMs = 130_000,
        bufferForPlaybackMs = 14_000,
        bufferForPlaybackAfterRebufferMs = 24_000,
        backBufferMs = AudioMuxLoadControl.BACK_BUFFER_MS,
        targetBufferBytes = 104 * 1024 * 1024
    );

    val targetBufferMb: Int
        get() = targetBufferBytes / (1024 * 1024)

    companion object {
        val DEFAULT: AudioMuxBufferPreset = BALANCED

        fun fromKey(raw: String?): AudioMuxBufferPreset {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.key == normalized } ?: DEFAULT
        }
    }
}

/**
 * Factory de LoadControl calibrado para estabilidade em TVs Android/Google TV
 * reproduzindo HLS do AudioMux (segmentos de 4s).
 */
object AudioMuxLoadControl {

    const val MIN_BUFFER_MS = 50_000
    const val MAX_BUFFER_MS = 90_000
    const val BUFFER_FOR_PLAYBACK_MS = 10_000
    const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 16_000
    const val BACK_BUFFER_MS = 2_000
    const val TARGET_BUFFER_BYTES = 64 * 1024 * 1024 // 64 MB

    val DEFAULT_PRESET: AudioMuxBufferPreset = AudioMuxBufferPreset.BALANCED

    fun describePreset(preset: AudioMuxBufferPreset = DEFAULT_PRESET): String {
        return "${preset.key} (${preset.minBufferMs / 1000}s-${preset.maxBufferMs / 1000}s, " +
            "start=${preset.bufferForPlaybackMs}ms, rebuffer=${preset.bufferForPlaybackAfterRebufferMs}ms, " +
            "${preset.targetBufferMb}MB target)"
    }

    @OptIn(UnstableApi::class)
    fun build(preset: AudioMuxBufferPreset = DEFAULT_PRESET): DefaultLoadControl {
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                preset.minBufferMs,
                preset.maxBufferMs,
                preset.bufferForPlaybackMs,
                preset.bufferForPlaybackAfterRebufferMs
            )
            .setBackBuffer(preset.backBufferMs, /* retainBackBufferFromKeyframe = */ false)
            .setTargetBufferBytes(preset.targetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }
}
