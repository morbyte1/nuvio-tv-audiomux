package com.nuvio.tv.audiomux

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AudioMuxRemoteStatus(
    val ok: Boolean,
    val stage: String,
    val message: String,
    val detail: String? = null,
    val bufferedSegments: Int = 0,
    val totalSegments: Int? = null,
    val cached: Boolean = false,
    val firstSegmentServed: Boolean = false
) {
    fun formattedBannerText(): String = sanitizeStageMessage(message)

    companion object {
        fun sanitizeStageMessage(raw: String): String {
            return raw
                .replace("•", " ")
                .replace("·", " ")
                .replace("...", "")
                .replace("…", "")
                .replace(Regex("\\s+"), " ")
                .trim()
                .trimEnd('.', ' ', '—', '-')
                .trim()
        }
    }
}

sealed class AudioMuxStatusFetchResult {
    data class Success(val status: AudioMuxRemoteStatus) : AudioMuxStatusFetchResult()
    data object NotSupported : AudioMuxStatusFetchResult()
    data object TransientError : AudioMuxStatusFetchResult()
}

/**
 * Cliente leve para `GET /proxy/hls/:token/status` no servidor nuvio-audiomux.
 * Permite exibir progresso real do backend durante carregamento e rebuffer.
 */
class AudioMuxStatusClient(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    suspend fun fetchStatus(statusUrl: String): AudioMuxStatusFetchResult = withContext(Dispatchers.IO) {
        val trimmed = statusUrl.trim()
        if (trimmed.isEmpty()) return@withContext AudioMuxStatusFetchResult.TransientError

        val request = Request.Builder()
            .url(trimmed)
            .header("Accept", "application/json")
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                when (response.code) {
                    404, 405, 501 -> return@withContext AudioMuxStatusFetchResult.NotSupported
                }
                if (!response.isSuccessful) {
                    return@withContext AudioMuxStatusFetchResult.TransientError
                }
                val body = response.body?.string().orEmpty()
                val parsed = parseJson(body) ?: return@withContext AudioMuxStatusFetchResult.TransientError
                AudioMuxStatusFetchResult.Success(parsed)
            }
        }.getOrElse {
            AudioMuxStatusFetchResult.TransientError
        }
    }

    companion object {
        private val STATUS_TOKEN_REGEX = Regex("^(https?://[^/]+(?:/.*?)?/proxy/(?:hls|smart)/[^/?#]+)(?:/.*)?$", RegexOption.IGNORE_CASE)

        fun buildStatusUrlFromStreamUrl(streamUrl: String?): String? {
            if (streamUrl.isNullOrBlank()) return null
            val match = STATUS_TOKEN_REGEX.find(streamUrl.trim()) ?: return null
            val base = match.groupValues.getOrNull(1)?.trimEnd('/') ?: return null
            return "$base/status"
        }

        fun parseJson(rawBody: String): AudioMuxRemoteStatus? {
            if (rawBody.isBlank()) return null
            return runCatching {
                val json = JSONObject(rawBody)
                val ok = json.optBoolean("ok", false)
                val stage = json.optString("stage", "").trim()
                val message = json.optString("message", "").trim()
                if (!ok || message.isEmpty()) return null
                val detail = json.optString("detail", "").trim().takeIf { it.isNotEmpty() && it != "null" }
                val totalSegments = if (json.has("totalSegments") && !json.isNull("totalSegments")) {
                    json.optInt("totalSegments", -1).takeIf { it >= 0 }
                } else {
                    null
                }
                AudioMuxRemoteStatus(
                    ok = true,
                    stage = stage,
                    message = message,
                    detail = detail,
                    bufferedSegments = json.optInt("bufferedSegments", 0).coerceAtLeast(0),
                    totalSegments = totalSegments,
                    cached = json.optBoolean("cached", false),
                    firstSegmentServed = json.optBoolean("firstSegmentServed", false)
                )
            }.getOrNull()
        }

        private fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(2500, TimeUnit.MILLISECONDS)
                .readTimeout(2500, TimeUnit.MILLISECONDS)
                .writeTimeout(2500, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false)
                .build()
        }
    }
}
