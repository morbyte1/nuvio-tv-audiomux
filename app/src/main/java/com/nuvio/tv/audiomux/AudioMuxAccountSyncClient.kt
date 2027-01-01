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

data class AudioMuxSyncProfile(
    val id: Int,
    val name: String,
    val avatarId: String? = null,
    val avatarColorHex: String = "#FFFFFF",
    val usesPrimaryAddons: Boolean = false,
    val pinEnabled: Boolean = false,
    val pinHashRecord: String? = null,
    val updatedAt: Long = 0L
)

data class AudioMuxSyncLibraryItem(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val year: Int? = null,
    val addedAt: Long = 0L,
    val removedAt: Long? = null,
    val updatedAt: Long = 0L
)

data class AudioMuxSyncWatchItem(
    val contentId: String,
    val videoId: String,
    val contentType: String,
    val name: String,
    val poster: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progressPercent: Double = 0.0,
    val watched: Boolean = false,
    val updatedAt: Long = 0L
)

data class AudioMuxAccountSnapshot(
    val revision: Int = 0,
    val updatedAt: Long = 0L,
    val profiles: List<AudioMuxSyncProfile> = emptyList(),
    val libraryByProfile: Map<Int, List<AudioMuxSyncLibraryItem>> = emptyMap(),
    val watchProgressByProfile: Map<Int, List<AudioMuxSyncWatchItem>> = emptyMap()
)

/**
 * Cliente HTTP para `/api/tv/v1/account-sync/...` no servidor nuvio-audiomux.
 * Sincroniza perfis, hash PBKDF2 de PIN (nunca texto claro), biblioteca e progresso
 * entre a TV e a página móvel `<serverUrl>/conta` sem depender de SimKL, MDBList ou Trakt.
 */
class AudioMuxAccountSyncClient(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private fun baseUrl(rawServerUrl: String): String =
        AudioMuxConfig.normalizeServerUrl(rawServerUrl).trimEnd('/')

    private fun Request.Builder.withBearer(token: String?): Request.Builder {
        val clean = token?.trim().orEmpty()
        if (clean.isNotEmpty()) header("Authorization", "Bearer $clean")
        return this
    }

    suspend fun fetchSnapshot(
        serverUrl: String,
        deviceToken: String?
    ): AudioMuxTvApiResult<AudioMuxAccountSnapshot> = withContext(Dispatchers.IO) {
        val base = baseUrl(serverUrl)
        if (base.isBlank()) return@withContext AudioMuxTvApiResult.Error("Servidor não configurado.")
        val req = Request.Builder()
            .url("$base/api/tv/v1/account-sync/snapshot")
            .header("Accept", "application/json")
            .withBearer(deviceToken)
            .get()
            .build()
        execute(req)
    }

    suspend fun mergeSnapshot(
        serverUrl: String,
        deviceToken: String?,
        localSnapshot: AudioMuxAccountSnapshot
    ): AudioMuxTvApiResult<AudioMuxAccountSnapshot> = withContext(Dispatchers.IO) {
        val base = baseUrl(serverUrl)
        if (base.isBlank()) return@withContext AudioMuxTvApiResult.Error("Servidor não configurado.")
        val payload = toJson(localSnapshot).toString()
        val req = Request.Builder()
            .url("$base/api/tv/v1/account-sync/merge")
            .header("Accept", "application/json")
            .withBearer(deviceToken)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        execute(req)
    }

    private fun execute(req: Request): AudioMuxTvApiResult<AudioMuxAccountSnapshot> {
        return runCatching {
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                when (response.code) {
                    404, 405, 501 -> AudioMuxTvApiResult.NotSupported
                    401 -> AudioMuxTvApiResult.PairingRequired
                    in 200..299 -> {
                        val parsed = parseEnvelope(raw)
                        if (parsed != null) {
                            AudioMuxTvApiResult.Success(parsed)
                        } else {
                            AudioMuxTvApiResult.Error("Resposta de sincronização inválida.", response.code)
                        }
                    }
                    else -> {
                        val msg = runCatching { JSONObject(raw).optString("error").takeIf { it.isNotBlank() } }
                            .getOrNull() ?: "Falha na sincronização (HTTP ${response.code})."
                        AudioMuxTvApiResult.Error(msg, response.code)
                    }
                }
            }
        }.getOrElse {
            AudioMuxTvApiResult.Error("Servidor indisponível para sincronização.")
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val PIN_HASH_REGEX = Regex("^[1-9]\\d{3,6}:[0-9a-f]{2,64}:[0-9a-f]{20,128}$", RegexOption.IGNORE_CASE)

        fun buildContaUrl(serverUrl: String): String {
            val base = AudioMuxConfig.normalizeServerUrl(serverUrl).trimEnd('/')
            return if (base.isBlank()) "" else "$base/conta"
        }

        fun isValidPinHashRecord(record: String?): Boolean {
            val clean = record?.trim().orEmpty()
            return clean.isNotEmpty() && PIN_HASH_REGEX.matches(clean)
        }

        fun mergeSnapshots(
            local: AudioMuxAccountSnapshot,
            remote: AudioMuxAccountSnapshot
        ): AudioMuxAccountSnapshot {
            val profilesMap = LinkedHashMap<Int, AudioMuxSyncProfile>()
            (local.profiles + remote.profiles).forEach { p ->
                val prev = profilesMap[p.id]
                if (prev == null || p.updatedAt >= prev.updatedAt) {
                    profilesMap[p.id] = p
                }
            }

            val profileKeys = (local.libraryByProfile.keys + remote.libraryByProfile.keys).sorted()
            val mergedLibrary = LinkedHashMap<Int, List<AudioMuxSyncLibraryItem>>()
            profileKeys.forEach { pid ->
                val byKey = LinkedHashMap<String, AudioMuxSyncLibraryItem>()
                (local.libraryByProfile[pid].orEmpty() + remote.libraryByProfile[pid].orEmpty()).forEach { item ->
                    val key = "${item.type}:${item.id}"
                    val prev = byKey[key]
                    if (prev == null || item.updatedAt >= prev.updatedAt) {
                        byKey[key] = item
                    }
                }
                mergedLibrary[pid] = byKey.values.sortedByDescending { it.updatedAt }
            }

            val wpKeys = (local.watchProgressByProfile.keys + remote.watchProgressByProfile.keys).sorted()
            val mergedWatch = LinkedHashMap<Int, List<AudioMuxSyncWatchItem>>()
            wpKeys.forEach { pid ->
                val byKey = LinkedHashMap<String, AudioMuxSyncWatchItem>()
                (local.watchProgressByProfile[pid].orEmpty() + remote.watchProgressByProfile[pid].orEmpty()).forEach { item ->
                    val key = "${item.contentId}|${item.videoId}"
                    val prev = byKey[key]
                    if (prev == null || item.updatedAt >= prev.updatedAt) {
                        byKey[key] = item
                    }
                }
                mergedWatch[pid] = byKey.values.sortedByDescending { it.updatedAt }
            }

            return AudioMuxAccountSnapshot(
                revision = maxOf(local.revision, remote.revision),
                updatedAt = maxOf(local.updatedAt, remote.updatedAt),
                profiles = profilesMap.values.sortedBy { it.id },
                libraryByProfile = mergedLibrary,
                watchProgressByProfile = mergedWatch
            )
        }

        fun toJson(snapshot: AudioMuxAccountSnapshot): JSONObject {
            return JSONObject().apply {
                put("profiles", JSONArray().apply {
                    snapshot.profiles.forEach { p ->
                        put(JSONObject().apply {
                            put("id", p.id)
                            put("name", p.name)
                            p.avatarId?.let { put("avatarId", it) }
                            put("avatarColorHex", p.avatarColorHex)
                            put("usesPrimaryAddons", p.usesPrimaryAddons)
                            put("pinEnabled", p.pinEnabled)
                            p.pinHashRecord?.takeIf(::isValidPinHashRecord)?.let { put("pinHashRecord", it) }
                            put("updatedAt", p.updatedAt)
                        })
                    }
                })
                put("libraryByProfile", JSONObject().apply {
                    snapshot.libraryByProfile.forEach { (pid, list) ->
                        put(pid.toString(), JSONArray().apply {
                            list.forEach { i ->
                                put(JSONObject().apply {
                                    put("id", i.id)
                                    put("type", i.type)
                                    put("name", i.name)
                                    i.poster?.let { put("poster", it) }
                                    i.year?.let { put("year", it) }
                                    put("addedAt", i.addedAt)
                                    if (i.removedAt != null) put("removedAt", i.removedAt)
                                    put("updatedAt", i.updatedAt)
                                })
                            }
                        })
                    }
                })
                put("watchProgressByProfile", JSONObject().apply {
                    snapshot.watchProgressByProfile.forEach { (pid, list) ->
                        put(pid.toString(), JSONArray().apply {
                            list.forEach { w ->
                                put(JSONObject().apply {
                                    put("contentId", w.contentId)
                                    put("videoId", w.videoId)
                                    put("contentType", w.contentType)
                                    put("name", w.name)
                                    w.poster?.let { put("poster", it) }
                                    w.season?.let { put("season", it) }
                                    w.episode?.let { put("episode", it) }
                                    put("positionMs", w.positionMs)
                                    put("durationMs", w.durationMs)
                                    put("progressPercent", w.progressPercent)
                                    put("watched", w.watched)
                                    put("updatedAt", w.updatedAt)
                                })
                            }
                        })
                    }
                })
            }
        }

        fun parseEnvelope(rawBody: String): AudioMuxAccountSnapshot? = runCatching {
            val root = JSONObject(rawBody)
            if (!root.optBoolean("ok", false)) return null
            val snap = root.optJSONObject("snapshot") ?: return null
            parseSnapshot(snap)
        }.getOrNull()

        fun parseSnapshot(snap: JSONObject): AudioMuxAccountSnapshot {
            val profiles = buildList {
                val arr = snap.optJSONArray("profiles") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optInt("id", -1)
                    if (id !in 1..8) continue
                    val hash = obj.optString("pinHashRecord", "").trim().takeIf(::isValidPinHashRecord)
                    add(
                        AudioMuxSyncProfile(
                            id = id,
                            name = obj.optString("name", "Perfil $id").ifBlank { "Perfil $id" },
                            avatarId = obj.optString("avatarId", "").takeIf { it.isNotBlank() && it != "null" },
                            avatarColorHex = obj.optString("avatarColorHex", "#FFFFFF").ifBlank { "#FFFFFF" },
                            usesPrimaryAddons = obj.optBoolean("usesPrimaryAddons", false),
                            pinEnabled = obj.optBoolean("pinEnabled", false),
                            pinHashRecord = hash,
                            updatedAt = obj.optLong("updatedAt", 0L).coerceAtLeast(0L)
                        )
                    )
                }
            }

            val libMap = LinkedHashMap<Int, List<AudioMuxSyncLibraryItem>>()
            val libObj = snap.optJSONObject("libraryByProfile")
            libObj?.keys()?.forEach { key ->
                val pid = key.toIntOrNull() ?: return@forEach
                val arr = libObj.optJSONArray(key) ?: return@forEach
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id", "").trim()
                        if (id.isEmpty()) continue
                        val removed = if (o.has("removedAt") && !o.isNull("removedAt")) {
                            o.optLong("removedAt", 0L).takeIf { it > 0L }
                        } else null
                        add(
                            AudioMuxSyncLibraryItem(
                                id = id,
                                type = if (o.optString("type") == "series") "series" else "movie",
                                name = o.optString("name", id).ifBlank { id },
                                poster = o.optString("poster", "").takeIf { it.isNotBlank() && it != "null" },
                                year = if (o.has("year") && !o.isNull("year")) o.optInt("year").takeIf { it in 1880..2100 } else null,
                                addedAt = o.optLong("addedAt", 0L).coerceAtLeast(0L),
                                removedAt = removed,
                                updatedAt = o.optLong("updatedAt", 0L).coerceAtLeast(0L)
                            )
                        )
                    }
                }
                libMap[pid] = items
            }

            val wpMap = LinkedHashMap<Int, List<AudioMuxSyncWatchItem>>()
            val wpObj = snap.optJSONObject("watchProgressByProfile")
            wpObj?.keys()?.forEach { key ->
                val pid = key.toIntOrNull() ?: return@forEach
                val arr = wpObj.optJSONArray(key) ?: return@forEach
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val contentId = o.optString("contentId", "").trim()
                        val videoId = o.optString("videoId", contentId).trim()
                        if (contentId.isEmpty() || videoId.isEmpty()) continue
                        add(
                            AudioMuxSyncWatchItem(
                                contentId = contentId,
                                videoId = videoId,
                                contentType = if (o.optString("contentType") == "series") "series" else "movie",
                                name = o.optString("name", contentId).ifBlank { contentId },
                                poster = o.optString("poster", "").takeIf { it.isNotBlank() && it != "null" },
                                season = if (o.has("season") && !o.isNull("season")) o.optInt("season").takeIf { it >= 0 } else null,
                                episode = if (o.has("episode") && !o.isNull("episode")) o.optInt("episode").takeIf { it >= 0 } else null,
                                positionMs = o.optLong("positionMs", 0L).coerceAtLeast(0L),
                                durationMs = o.optLong("durationMs", 0L).coerceAtLeast(0L),
                                progressPercent = o.optDouble("progressPercent", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 100.0) ?: 0.0,
                                watched = o.optBoolean("watched", false),
                                updatedAt = o.optLong("updatedAt", 0L).coerceAtLeast(0L)
                            )
                        )
                    }
                }
                wpMap[pid] = items
            }

            return AudioMuxAccountSnapshot(
                revision = snap.optInt("revision", 0).coerceAtLeast(0),
                updatedAt = snap.optLong("updatedAt", 0L).coerceAtLeast(0L),
                profiles = profiles,
                libraryByProfile = libMap,
                watchProgressByProfile = wpMap
            )
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5000, TimeUnit.MILLISECONDS)
            .readTimeout(10000, TimeUnit.MILLISECONDS)
            .writeTimeout(10000, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
}
