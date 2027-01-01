package com.nuvio.tv.audiomux

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class AudioMuxTvApiResult<out T> {
    data class Success<T>(val value: T) : AudioMuxTvApiResult<T>()
    data object NotSupported : AudioMuxTvApiResult<Nothing>()
    data object PairingRequired : AudioMuxTvApiResult<Nothing>()
    data class Error(val messagePtBr: String, val httpCode: Int? = null) : AudioMuxTvApiResult<Nothing>()
}

data class AudioMuxTvCapabilities(
    val apiVersion: Int,
    val pairingRequired: Boolean,
    val liveSync: Boolean,
    val autoSync: Boolean,
    val switchAudio: Boolean,
    val audioProfile: Boolean,
    val subtitleNext: Boolean,
    val blockSource: Boolean,
    val profile: Boolean,
    val caches: Boolean,
    val prewarm: Boolean,
    val accountSync: Boolean = false
)

data class AudioMuxAutoSyncOutcome(
    val applied: Boolean,
    val offsetSeconds: Double?,
    val confidence: String? = null,
    val message: String? = null
)

data class AudioMuxTvAudioTrack(
    val audioKey: String,
    val label: String
)

data class AudioMuxTvPlaybackControls(
    val canonicalId: String,
    val pairFingerprint: String,
    val audioOffsetSeconds: Double,
    val subtitleOffsetSeconds: Double,
    val vocalClarityMode: String,
    val downmixMode: String,
    val audioTracks: List<AudioMuxTvAudioTrack>
)

data class AudioMuxTvDeviceProfile(
    val clientId: String,
    val allowedResolutions: List<String>,
    val smartPlayEnabled: Boolean,
    val includeOriginalTracks: Boolean,
    val audioDeliveryMode: String,
    val twoUsersMode: Boolean
) {
    val allows4k: Boolean get() = allowedResolutions.contains("2160p")
}

data class AudioMuxTvCachedTitle(
    val pairFingerprint: String,
    val canonicalId: String,
    val title: String,
    val sizeBytes: Long
)

data class AudioMuxTvPairingStart(
    val code: String,
    val expiresAt: Long
)

sealed class AudioMuxTvPairingPoll {
    data object Pending : AudioMuxTvPairingPoll()
    data class Approved(val token: String) : AudioMuxTvPairingPoll()
    data object Expired : AudioMuxTvPairingPoll()
}

/**
 * Cliente HTTP aditivo para a API `/api/tv/v1` no `nuvio-audiomux`.
 * Nunca usa `ADMIN_PIN`, nunca chama `/api/v2` e degrada graciosamente
 * quando o servidor não suporta a API (`404`/`405`/`501`) ou exige pareamento (`401`).
 */
class AudioMuxTvApiClient(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private fun baseUrl(rawServerUrl: String): String =
        AudioMuxConfig.normalizeServerUrl(rawServerUrl).trimEnd('/')

    private fun Request.Builder.withBearer(token: String?): Request.Builder {
        val clean = token?.trim().orEmpty()
        if (clean.isNotEmpty()) {
            header("Authorization", "Bearer $clean")
        }
        return this
    }

    private fun <T> mapHttpResponse(
        code: Int,
        rawBody: String,
        parser: (String) -> T?
    ): AudioMuxTvApiResult<T> {
        return when (code) {
            404, 405, 501 -> AudioMuxTvApiResult.NotSupported
            401 -> AudioMuxTvApiResult.PairingRequired
            in 200..299 -> {
                val parsed = parser(rawBody)
                if (parsed != null) {
                    AudioMuxTvApiResult.Success(parsed)
                } else {
                    AudioMuxTvApiResult.Error("Resposta inválida do servidor.", code)
                }
            }
            else -> {
                val msg = runCatching {
                    JSONObject(rawBody).optString("error").takeIf { it.isNotBlank() }
                }.getOrNull() ?: "Falha na comunicação com o servidor (HTTP $code)."
                AudioMuxTvApiResult.Error(msg, code)
            }
        }
    }

    private suspend fun <T> executeRequest(
        request: Request,
        parser: (String) -> T?
    ): AudioMuxTvApiResult<T> = executeRequestWithClient(httpClient, request, parser)

    internal suspend fun <T> executeRequestWithClient(
        targetClient: OkHttpClient,
        request: Request,
        parser: (String) -> T?
    ): AudioMuxTvApiResult<T> = withContext(Dispatchers.IO) {
        runCatching {
            targetClient.newCall(request).execute().use { response ->
                val url = request.url
                val origin = "${url.scheme}://${url.host}${if (url.port != 80 && url.port != 443) ":${url.port}" else ""}"
                AudioMuxHealthMonitor.markObservedOnlineShared(origin)
                val body = response.body?.string().orEmpty()
                mapHttpResponse(response.code, body, parser)
            }
        }.getOrElse {
            AudioMuxTvApiResult.Error("Servidor indisponível no momento.")
        }
    }

    suspend fun getCapabilities(serverUrl: String): AudioMuxTvApiResult<AudioMuxTvCapabilities> {
        val base = baseUrl(serverUrl)
        if (base.isBlank()) return AudioMuxTvApiResult.Error("Servidor não configurado.")
        val req = Request.Builder()
            .url("$base/api/tv/v1/capabilities")
            .header("Accept", "application/json")
            .get()
            .build()
        return executeRequest(req, Companion::parseCapabilities)
    }

    suspend fun startPairing(
        serverUrl: String,
        deviceName: String = "Nuvio Arc"
    ): AudioMuxTvApiResult<AudioMuxTvPairingStart> {
        val base = baseUrl(serverUrl)
        if (base.isBlank()) return AudioMuxTvApiResult.Error("Servidor não configurado.")
        val payload = JSONObject().put("deviceName", deviceName.take(48)).toString()
        val req = Request.Builder()
            .url("$base/api/tv/v1/pair/start")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRequest(req, Companion::parsePairingStart)
    }

    suspend fun pollPairing(
        serverUrl: String,
        code: String
    ): AudioMuxTvApiResult<AudioMuxTvPairingPoll> {
        val base = baseUrl(serverUrl)
        val cleanCode = code.trim().uppercase()
        if (base.isBlank() || cleanCode.isBlank()) return AudioMuxTvApiResult.Error("Código inválido.")
        val req = Request.Builder()
            .url("$base/api/tv/v1/pair/poll/$cleanCode")
            .get()
            .build()
        return withContext(Dispatchers.IO) {
            runCatching {
                httpClient.newCall(req).execute().use { response ->
                    when (response.code) {
                        404 -> AudioMuxTvApiResult.Success(AudioMuxTvPairingPoll.Expired)
                        405, 501 -> AudioMuxTvApiResult.NotSupported
                        in 200..299 -> {
                            val parsed = parsePairingPoll(response.body?.string().orEmpty())
                            if (parsed != null) {
                                AudioMuxTvApiResult.Success(parsed)
                            } else {
                                AudioMuxTvApiResult.Error("Resposta inválida no pareamento.", response.code)
                            }
                        }
                        else -> AudioMuxTvApiResult.Error("Falha ao verificar pareamento (HTTP ${response.code}).", response.code)
                    }
                }
            }.getOrElse {
                AudioMuxTvApiResult.Error("Servidor indisponível no pareamento.")
            }
        }
    }

    suspend fun getPlaybackControls(
        serverUrl: String,
        hlsToken: String,
        deviceToken: String?
    ): AudioMuxTvApiResult<AudioMuxTvPlaybackControls> {
        val base = baseUrl(serverUrl)
        val req = Request.Builder()
            .url("$base/api/tv/v1/playback/$hlsToken/controls")
            .withBearer(deviceToken)
            .get()
            .build()
        return executeRequest(req, Companion::parsePlaybackControls)
    }

    private val autoSyncClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5000, TimeUnit.MILLISECONDS)
            .readTimeout(45000, TimeUnit.MILLISECONDS)
            .writeTimeout(5000, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    suspend fun adjustSyncDetailed(
        serverUrl: String,
        hlsToken: String,
        deviceToken: String?,
        autoSync: Boolean = true
    ): AudioMuxTvApiResult<AudioMuxAutoSyncOutcome> {
        val base = baseUrl(serverUrl)
        val json = JSONObject().put("autoSync", autoSync)
        val req = Request.Builder()
            .url("$base/api/tv/v1/playback/$hlsToken/sync")
            .withBearer(deviceToken)
            .post(json.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRequestWithClient(autoSyncClient, req, Companion::parseAutoSyncResponse)
    }

    suspend fun adjustSync(
        serverUrl: String,
        hlsToken: String,
        deviceToken: String?,
        deltaSeconds: Double? = null,
        autoSync: Boolean = false
    ): AudioMuxTvApiResult<Double?> {
        val base = baseUrl(serverUrl)
        val json = JSONObject().apply {
            if (autoSync) {
                put("autoSync", true)
            } else {
                put("deltaSeconds", (deltaSeconds ?: 0.0).coerceIn(-5.0, 5.0))
            }
        }
        val req = Request.Builder()
            .url("$base/api/tv/v1/playback/$hlsToken/sync")
            .withBearer(deviceToken)
            .post(json.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val targetClient = if (autoSync) autoSyncClient else httpClient
        return executeRequestWithClient(targetClient, req) { body ->
            parseAutoSyncResponse(body)?.offsetSeconds ?: 0.0
        }
    }

    suspend fun switchAudio(
        serverUrl: String,
        hlsToken: String,
        deviceToken: String?,
        audioKey: String
    ): AudioMuxTvApiResult<Boolean> {
        val base = baseUrl(serverUrl)
        val body = JSONObject().put("audioKey", audioKey).toString()
        val req = Request.Builder()
            .url("$base/api/tv/v1/playback/$hlsToken/switch-audio")
            .withBearer(deviceToken)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRequest(req) { raw ->
            runCatching { JSONObject(raw).optBoolean("ok", false).takeIf { it } }.getOrNull()
        }
    }

    suspend fun updateAudioProfile(
        serverUrl: String,
        hlsToken: String,
        deviceToken: String?,
        vocalClarityMode: String? = null,
        downmixMode: String? = null
    ): AudioMuxTvApiResult<Boolean> {
        val base = baseUrl(serverUrl)
        val json = JSONObject().apply {
            vocalClarityMode?.let { put("audioVocalClarityMode", it) }
            downmixMode?.let { put("audioMultichannelDownmix", it) }
        }
        val req = Request.Builder()
            .url("$base/api/tv/v1/playback/$hlsToken/audio-profile")
            .withBearer(deviceToken)
            .put(json.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRequest(req) { raw ->
            runCatching { JSONObject(raw).optBoolean("ok", false).takeIf { it } }.getOrNull()
        }
    }

    suspend fun nextSubtitle(
        serverUrl: String,
        hlsToken: String,
        deviceToken: String?,
        kind: String = "forced"
    ): AudioMuxTvApiResult<Boolean> {
        val base = baseUrl(serverUrl)
        val body = JSONObject().put("kind", if (kind == "full") "full" else "forced").toString()
        val req = Request.Builder()
            .url("$base/api/tv/v1/playback/$hlsToken/subtitle-next")
            .withBearer(deviceToken)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRequest(req) { raw ->
            runCatching { JSONObject(raw).optBoolean("ok", false).takeIf { it } }.getOrNull()
        }
    }

    suspend fun blockCurrentSource(
        serverUrl: String,
        hlsToken: String,
        deviceToken: String?
    ): AudioMuxTvApiResult<Boolean> {
        val base = baseUrl(serverUrl)
        val req = Request.Builder()
            .url("$base/api/tv/v1/playback/$hlsToken/block-source")
            .withBearer(deviceToken)
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRequest(req) { raw ->
            runCatching { JSONObject(raw).optBoolean("ok", false).takeIf { it } }.getOrNull()
        }
    }

    suspend fun deleteCacheForSource(
        serverUrl: String,
        hlsToken: String,
        deviceToken: String?
    ): AudioMuxTvApiResult<Boolean> {
        val base = baseUrl(serverUrl)
        val req = Request.Builder()
            .url("$base/api/tv/v1/playback/$hlsToken/delete-cache")
            .withBearer(deviceToken)
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRequest(req) { raw ->
            runCatching {
                val obj = JSONObject(raw)
                if (!obj.optBoolean("ok", false)) return@runCatching null
                obj.optBoolean("deleted", false)
            }.getOrNull()
        }
    }

    suspend fun prewarmTitle(
        serverUrl: String,
        deviceToken: String?,
        canonicalId: String,
        contentType: String,
        episodesAhead: Int = 0,
        profileId: String? = null,
        hlsToken: String? = null
    ): AudioMuxTvApiResult<Boolean> {
        val base = baseUrl(serverUrl)
        val type = if (contentType.equals("series", ignoreCase = true)) "series" else "movie"
        val json = JSONObject().apply {
            put("canonicalId", canonicalId.trim())
            put("type", type)
            put("episodesAhead", episodesAhead.coerceIn(0, 5))
            if (!profileId.isNullOrBlank()) put("profileId", profileId.trim().take(48))
            if (!hlsToken.isNullOrBlank()) put("hlsToken", hlsToken.trim())
        }
        val req = Request.Builder()
            .url("$base/api/tv/v1/prewarm")
            .withBearer(deviceToken)
            .post(json.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRequest(req) { raw ->
            runCatching { JSONObject(raw).optBoolean("ok", false).takeIf { it } }.getOrNull()
        }
    }

    suspend fun getProfile(
        serverUrl: String,
        clientId: String,
        deviceToken: String?
    ): AudioMuxTvApiResult<AudioMuxTvDeviceProfile> {
        val base = baseUrl(serverUrl)
        val cleanId = AudioMuxConfig.normalizeClientId(clientId).ifBlank { "default" }
        val req = Request.Builder()
            .url("$base/api/tv/v1/profile/$cleanId")
            .withBearer(deviceToken)
            .get()
            .build()
        return executeRequest(req, Companion::parseDeviceProfile)
    }

    suspend fun updateProfile(
        serverUrl: String,
        clientId: String,
        deviceToken: String?,
        allowedResolutions: List<String>? = null,
        smartPlayEnabled: Boolean? = null,
        includeOriginalTracks: Boolean? = null,
        audioDeliveryMode: String? = null,
        twoUsersMode: Boolean? = null
    ): AudioMuxTvApiResult<AudioMuxTvDeviceProfile> {
        val base = baseUrl(serverUrl)
        val cleanId = AudioMuxConfig.normalizeClientId(clientId).ifBlank { "default" }
        val json = JSONObject().apply {
            allowedResolutions?.let { list ->
                put("allowedResolutions", JSONArray(list))
            }
            smartPlayEnabled?.let { put("smartPlayEnabled", it) }
            includeOriginalTracks?.let { put("hlsIncludeOriginalTracks", it) }
            audioDeliveryMode?.let { put("hlsAudioDeliveryMode", it) }
            twoUsersMode?.let { put("twoUsersMode", it) }
        }
        val req = Request.Builder()
            .url("$base/api/tv/v1/profile/$cleanId")
            .withBearer(deviceToken)
            .put(json.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeRequest(req, Companion::parseDeviceProfile)
    }

    suspend fun listCaches(
        serverUrl: String,
        deviceToken: String?
    ): AudioMuxTvApiResult<List<AudioMuxTvCachedTitle>> {
        val base = baseUrl(serverUrl)
        val req = Request.Builder()
            .url("$base/api/tv/v1/caches")
            .withBearer(deviceToken)
            .get()
            .build()
        return executeRequest(req, Companion::parseCachesList)
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val HLS_TOKEN_EXTRACT_REGEX = Regex("/proxy/hls/([^/?#]+)", RegexOption.IGNORE_CASE)

        fun extractHlsTokenFromUrl(streamUrl: String?): String? {
            if (streamUrl.isNullOrBlank()) return null
            return HLS_TOKEN_EXTRACT_REGEX.find(streamUrl.trim())
                ?.groupValues
                ?.getOrNull(1)
                ?.takeIf { it.isNotBlank() }
        }

        fun parseCapabilities(rawBody: String): AudioMuxTvCapabilities? = runCatching {
            val json = JSONObject(rawBody)
            if (!json.optBoolean("ok", false)) return null
            val features = json.optJSONObject("features") ?: JSONObject()
            AudioMuxTvCapabilities(
                apiVersion = json.optInt("apiVersion", 1),
                pairingRequired = json.optBoolean("pairingRequired", false),
                liveSync = features.optBoolean("liveSync", false),
                autoSync = features.optBoolean("autoSync", false),
                switchAudio = features.optBoolean("switchAudio", false),
                audioProfile = features.optBoolean("audioProfile", false),
                subtitleNext = features.optBoolean("subtitleNext", false),
                blockSource = features.optBoolean("blockSource", false),
                profile = features.optBoolean("profile", false),
                caches = features.optBoolean("caches", false),
                prewarm = features.optBoolean("prewarm", false),
                accountSync = features.optBoolean("accountSync", false)
            )
        }.getOrNull()

        fun parseAutoSyncResponse(rawBody: String): AudioMuxAutoSyncOutcome? = runCatching {
            val obj = JSONObject(rawBody)
            if (!obj.optBoolean("ok", false)) return null
            val res = obj.optJSONObject("result")
            val offset = when {
                res != null && res.has("offsetSeconds") && !res.isNull("offsetSeconds") ->
                    res.optDouble("offsetSeconds").takeIf { !it.isNaN() }
                obj.has("audioOffsetSeconds") && !obj.isNull("audioOffsetSeconds") ->
                    obj.optDouble("audioOffsetSeconds").takeIf { !it.isNaN() }
                else -> null
            }
            val confidence = res?.optString("confidence", "")?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
            val message = res?.optString("message", "")?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
            val applied = res?.optBoolean("applied", true) ?: true
            AudioMuxAutoSyncOutcome(
                applied = applied,
                offsetSeconds = offset,
                confidence = confidence,
                message = message
            )
        }.getOrNull()

        fun parsePairingStart(rawBody: String): AudioMuxTvPairingStart? = runCatching {
            val json = JSONObject(rawBody)
            if (!json.optBoolean("ok", false)) return null
            val code = json.optString("code", "").trim().uppercase()
            if (code.length != 6) return null
            AudioMuxTvPairingStart(code = code, expiresAt = json.optLong("expiresAt", 0L))
        }.getOrNull()

        fun parsePairingPoll(rawBody: String): AudioMuxTvPairingPoll? = runCatching {
            val json = JSONObject(rawBody)
            if (!json.optBoolean("ok", false)) return null
            when (json.optString("status", "")) {
                "approved" -> {
                    val token = json.optString("token", "").trim()
                    if (token.isNotEmpty()) AudioMuxTvPairingPoll.Approved(token) else null
                }
                "pending" -> AudioMuxTvPairingPoll.Pending
                else -> null
            }
        }.getOrNull()

        fun parsePlaybackControls(rawBody: String): AudioMuxTvPlaybackControls? = runCatching {
            val json = JSONObject(rawBody)
            if (!json.optBoolean("ok", false)) return null
            val arr = json.optJSONArray("audioTracks") ?: JSONArray()
            val tracks = buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val key = item.optString("audioKey", "").trim()
                    if (key.isEmpty()) continue
                    add(AudioMuxTvAudioTrack(key, item.optString("label", "Áudio PT-BR")))
                }
            }
            AudioMuxTvPlaybackControls(
                canonicalId = json.optString("canonicalId", ""),
                pairFingerprint = json.optString("pairFingerprint", ""),
                audioOffsetSeconds = json.optDouble("audioOffsetSeconds", 0.0),
                subtitleOffsetSeconds = json.optDouble("subtitleOffsetSeconds", 0.0),
                vocalClarityMode = json.optString("audioVocalClarityMode", "off"),
                downmixMode = json.optString("audioMultichannelDownmix", "cinema_balanced"),
                audioTracks = tracks
            )
        }.getOrNull()

        fun parseDeviceProfile(rawBody: String): AudioMuxTvDeviceProfile? = runCatching {
            val json = JSONObject(rawBody)
            if (!json.optBoolean("ok", false)) return null
            val p = json.optJSONObject("profile") ?: return null
            val resArr = p.optJSONArray("allowedResolutions") ?: JSONArray()
            val resolutions = buildList {
                for (i in 0 until resArr.length()) {
                    val r = resArr.optString(i, "").trim()
                    if (r.isNotEmpty()) add(r)
                }
            }
            AudioMuxTvDeviceProfile(
                clientId = p.optString("clientId", "default"),
                allowedResolutions = resolutions,
                smartPlayEnabled = p.optBoolean("smartPlayEnabled", true),
                includeOriginalTracks = p.optBoolean("hlsIncludeOriginalTracks", false),
                audioDeliveryMode = p.optString("hlsAudioDeliveryMode", "demuxed"),
                twoUsersMode = p.optBoolean("twoUsersMode", false)
            )
        }.getOrNull()

        fun parseCachesList(rawBody: String): List<AudioMuxTvCachedTitle>? = runCatching {
            val json = JSONObject(rawBody)
            if (!json.optBoolean("ok", false)) return null
            val arr = json.optJSONArray("caches") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    add(
                        AudioMuxTvCachedTitle(
                            pairFingerprint = item.optString("pairFingerprint", ""),
                            canonicalId = item.optString("canonicalId", ""),
                            title = item.optString("title", "").ifBlank { item.optString("canonicalId", "") },
                            sizeBytes = item.optLong("sizeBytes", 0L).coerceAtLeast(0L)
                        )
                    )
                }
            }
        }.getOrNull()

        private fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(4000, TimeUnit.MILLISECONDS)
                .readTimeout(5000, TimeUnit.MILLISECONDS)
                .writeTimeout(5000, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false)
                .build()
        }
    }
}
