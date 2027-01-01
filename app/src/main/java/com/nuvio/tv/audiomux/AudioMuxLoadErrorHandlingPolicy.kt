package com.nuvio.tv.audiomux

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import java.util.concurrent.atomic.AtomicLong

/**
 * Política de retry focada em streams `/proxy/hls/` do servidor nuvio-audiomux.
 *
 * O servidor responde HTTP `503` com `Retry-After: 1` enquanto um segmento HLS
 * ainda está sendo gerado pelo FFmpeg. Esta política respeita o header `Retry-After`
 * dentro de um teto seguro de tempo antes de devolver `C.TIME_UNSET` para failover.
 */
@OptIn(UnstableApi::class)
class AudioMuxLoadErrorHandlingPolicy(
    private val maxRetryWaitBeforeFirstFrameMs: Long = DEFAULT_START_CEILING_MS,
    private val maxRetryWaitAfterFirstFrameMs: Long = DEFAULT_PLAYING_CEILING_MS,
    private val retryAfterCapMs: Long = DEFAULT_RETRY_AFTER_CAP_MS,
    private val onSegmentWait503: (() -> Unit)? = null
) : DefaultLoadErrorHandlingPolicy(DEFAULT_MIN_RETRY_COUNT) {

    private val last503HitMs = AtomicLong(0L)
    private val streak503StartMs = AtomicLong(0L)

    @Volatile
    private var firstFrameRendered: Boolean = false

    fun markFirstFrameRendered() {
        firstFrameRendered = true
    }

    fun resetStreak() {
        last503HitMs.set(0L)
        streak503StartMs.set(0L)
    }

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val httpError = loadErrorInfo.exception.findHttpResponseException()
        val requestUrl = loadErrorInfo.loadEventInfo.uri.toString()

        if (httpError != null) {
            val code = httpError.responseCode
            if (code == 410) {
                return C.TIME_UNSET
            }
            val transientDelay = computeTransientHttpRetryDelayMs(
                statusCode = code,
                errorCount = loadErrorInfo.errorCount,
                requestUrl = requestUrl
            )
            if (transientDelay != null) {
                return transientDelay
            }
            if (code == 503 && isAudioMuxHlsUrl(requestUrl)) {
                val now = SystemClock.elapsedRealtime()
                val last = last503HitMs.getAndSet(now)
                val streakStart = computeUpdatedStreakStartMs(last, streak503StartMs.get(), now)
                streak503StartMs.set(streakStart)
                val streakMs = now - streakStart
                val ceilingMs = currentCeilingMs()
                if (streakMs > ceilingMs) {
                    resetStreak()
                    return C.TIME_UNSET
                }
                onSegmentWait503?.invoke()
                val retryAfterMs = parseRetryAfterMs(httpError)
                return computeDelayMs(loadErrorInfo.errorCount, retryAfterMs, retryAfterCapMs)
            }
        }

        return super.getRetryDelayMsFor(loadErrorInfo)
    }

    override fun getMinimumLoadableRetryCount(dataType: Int): Int {
        val last = last503HitMs.get()
        if (isWithinRetryStreak(
                lastHitMs = last,
                streakStartMs = streak503StartMs.get(),
                nowMs = SystemClock.elapsedRealtime(),
                ceilingMs = currentCeilingMs()
            )
        ) {
            return Int.MAX_VALUE
        }
        return super.getMinimumLoadableRetryCount(dataType)
    }

    private fun currentCeilingMs(): Long =
        if (firstFrameRendered) maxRetryWaitAfterFirstFrameMs else maxRetryWaitBeforeFirstFrameMs

    private fun Throwable?.findHttpResponseException(): HttpDataSource.InvalidResponseCodeException? {
        var current: Throwable? = this
        var depth = 0
        while (current != null && depth < 10) {
            if (current is HttpDataSource.InvalidResponseCodeException) {
                return current
            }
            current = current.cause
            depth++
        }
        return null
    }

    companion object {
        const val DEFAULT_MIN_RETRY_COUNT = 6
        const val DEFAULT_START_CEILING_MS = 65_000L
        const val DEFAULT_PLAYING_CEILING_MS = 75_000L
        const val DEFAULT_RETRY_AFTER_CAP_MS = 5_000L
        const val STREAK_QUIET_RESET_MS = 35_000L
        const val TRANSIENT_HTTP_RETRY_DELAY_MS = 1_500L

        fun isAudioMuxHlsUrl(url: String): Boolean {
            return url.contains("/proxy/hls/", ignoreCase = true)
        }

        fun isWithinRetryStreak(
            lastHitMs: Long,
            streakStartMs: Long,
            nowMs: Long,
            ceilingMs: Long,
            quietResetMs: Long = STREAK_QUIET_RESET_MS
        ): Boolean {
            if (lastHitMs == 0L) return false
            return (nowMs - lastHitMs) <= quietResetMs && (nowMs - streakStartMs) <= ceilingMs
        }

        fun computeUpdatedStreakStartMs(
            lastHitMs: Long,
            currentStreakStartMs: Long,
            nowMs: Long,
            quietResetMs: Long = STREAK_QUIET_RESET_MS
        ): Long {
            return if (lastHitMs == 0L || currentStreakStartMs == 0L || nowMs - lastHitMs > quietResetMs) {
                nowMs
            } else {
                currentStreakStartMs
            }
        }

        fun computeTransientHttpRetryDelayMs(
            statusCode: Int,
            errorCount: Int,
            requestUrl: String
        ): Long? {
            if (errorCount == 1 && (statusCode == 502 || statusCode == 504) && isAudioMuxHlsUrl(requestUrl)) {
                return TRANSIENT_HTTP_RETRY_DELAY_MS
            }
            return null
        }

        fun parseRetryAfterMs(httpError: HttpDataSource.InvalidResponseCodeException): Long? {
            val rawHeader = httpError.headerFields.entries
                .firstOrNull { it.key?.equals("Retry-After", ignoreCase = true) == true }
                ?.value
                ?.firstOrNull()
                ?.trim()
                ?: return null
            val seconds = rawHeader.toLongOrNull() ?: return null
            return if (seconds >= 0L) seconds * 1000L else null
        }

        fun computeDelayMs(errorCount: Int, retryAfterMs: Long?, capMs: Long): Long {
            val asked = retryAfterMs?.coerceIn(250L, capMs)
            if (asked != null) return asked
            return (1000L * errorCount.coerceAtLeast(1)).coerceAtMost(capMs)
        }
    }
}
