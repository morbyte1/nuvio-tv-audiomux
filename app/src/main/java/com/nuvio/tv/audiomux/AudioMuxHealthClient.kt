package com.nuvio.tv.audiomux

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Snapshot tipado de GET /health do servidor nuvio-audiomux.
 */
data class AudioMuxHealthStatus(
    val online: Boolean,
    val ok: Boolean = false,
    val status: String = "offline",
    val uptimeSeconds: Long = 0L,
    val ffmpegAvailable: Boolean = false,
    val ffprobeAvailable: Boolean = false,
    val activeHlsJobs: Int = 0,
    val completedCaches: Int = 0,
    val cacheDiskMb: Double = 0.0,
    val cacheRamMb: Double = 0.0,
    val diskFreeMb: Double = 0.0,
    val diskTotalMb: Double = 0.0,
    val checkedUrl: String = "",
    val errorMessage: String? = null
) {
    val isDegraded: Boolean
        get() = online && (!ok || status.equals("degraded", ignoreCase = true) || !ffmpegAvailable || !ffprobeAvailable)

    fun summaryPtBr(): String = when {
        !online -> errorMessage ?: "Servidor offline ou inacessível."
        isDegraded -> buildString {
            append("Online (degradado)")
            if (!ffmpegAvailable || !ffprobeAvailable) append(" • FFmpeg indisponível")
            if (activeHlsJobs > 0) append(" • $activeHlsJobs job(s) ativo(s)")
        }
        else -> buildString {
            append("Online")
            append(" • FFmpeg OK")
            if (activeHlsJobs > 0) append(" • $activeHlsJobs job(s) ativo(s)")
            if (diskFreeMb > 0.0) {
                val gb = diskFreeMb / 1024.0
                append(" • %.1f GB livres".format(gb))
            }
        }
    }
}

@Singleton
class AudioMuxHealthClient @Inject constructor() {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    suspend fun check(serverUrl: String): AudioMuxHealthStatus = withContext(Dispatchers.IO) {
        val normalized = AudioMuxConfig.normalizeServerUrl(serverUrl)
        if (normalized.isBlank()) {
            return@withContext AudioMuxHealthStatus(
                online = false,
                errorMessage = "URL do servidor não configurada."
            )
        }
        val healthUrl = "$normalized/health"
        val request = runCatching {
            Request.Builder()
                .url(healthUrl)
                .header("Accept", "application/json")
                .get()
                .build()
        }.getOrElse {
            return@withContext AudioMuxHealthStatus(
                online = false,
                checkedUrl = normalized,
                errorMessage = "URL do servidor inválida."
            )
        }

        repeat(2) { attempt ->
            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    return@withContext parseHealthResponse(response.code, body, normalized)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                if (attempt == 0) {
                    delay(IO_RETRY_DELAY_MS)
                }
            }
        }
        AudioMuxHealthStatus(
            online = false,
            checkedUrl = normalized,
            errorMessage = "Servidor offline na rede."
        )
    }

    companion object {
        const val IO_RETRY_DELAY_MS = 500L

        fun parseHealthResponse(
            httpCode: Int,
            rawBody: String,
            normalizedUrl: String
        ): AudioMuxHealthStatus {
            val isSuccess = httpCode in 200..299
            if (!isSuccess && httpCode != 503) {
                return AudioMuxHealthStatus(
                    online = false,
                    checkedUrl = normalizedUrl,
                    errorMessage = "Servidor respondeu com HTTP $httpCode."
                )
            }

            val json = runCatching { JSONObject(rawBody) }.getOrNull()
            if (json == null) {
                return AudioMuxHealthStatus(
                    online = false,
                    checkedUrl = normalizedUrl,
                    errorMessage = if (isSuccess) {
                        "Resposta inválida de saúde do servidor."
                    } else {
                        "Servidor respondeu com HTTP $httpCode."
                    }
                )
            }

            if (httpCode == 503 && !json.has("status") && !json.has("ffmpegAvailable")) {
                return AudioMuxHealthStatus(
                    online = false,
                    checkedUrl = normalizedUrl,
                    errorMessage = "Servidor respondeu com HTTP $httpCode."
                )
            }

            val defaultStatus = if (isSuccess) "ok" else "degraded"
            val parsedStatus = if (json.isNull("status")) {
                defaultStatus
            } else {
                json.optString("status", defaultStatus).ifBlank { defaultStatus }
            }

            return AudioMuxHealthStatus(
                online = true,
                ok = if (isSuccess) json.optBoolean("ok", false) else false,
                status = parsedStatus,
                uptimeSeconds = json.optLong("uptimeSeconds", 0L),
                ffmpegAvailable = json.optBoolean("ffmpegAvailable", false),
                ffprobeAvailable = json.optBoolean("ffprobeAvailable", false),
                activeHlsJobs = json.optInt("activeHlsJobs", 0),
                completedCaches = json.optInt("completedCaches", 0),
                cacheDiskMb = json.optDouble("cacheDiskMb", 0.0).takeIf { it.isFinite() } ?: 0.0,
                cacheRamMb = json.optDouble("cacheRamMb", 0.0).takeIf { it.isFinite() } ?: 0.0,
                diskFreeMb = json.optDouble("diskFreeMb", 0.0).takeIf { it.isFinite() } ?: 0.0,
                diskTotalMb = json.optDouble("diskTotalMb", 0.0).takeIf { it.isFinite() } ?: 0.0,
                checkedUrl = normalizedUrl
            )
        }
    }
}
