package com.nuvio.tv.audiomux

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

private val Context.audioMuxConfigDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "audiomux_config",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/**
 * Configuração persistida do servidor AudioMux (LAN, fallback Tailscale/HTTPS e clientId).
 */
data class AudioMuxConfig(
    val serverUrl: String = "",
    val fallbackUrl: String = "",
    val clientId: String = "",
    val useFallbackAsActive: Boolean = false,
    val bufferPreset: AudioMuxBufferPreset = AudioMuxBufferPreset.DEFAULT,
    val streamingModeEnabled: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val deviceToken: String = ""
) {
    val activeServerUrl: String
        get() = if (useFallbackAsActive && fallbackUrl.isNotBlank()) {
            fallbackUrl
        } else {
            serverUrl.ifBlank { fallbackUrl }
        }

    val isConfigured: Boolean
        get() = activeServerUrl.isNotBlank()

    fun manifestUrl(baseUrl: String = activeServerUrl): String {
        val normalized = normalizeServerUrl(baseUrl)
        if (normalized.isBlank()) return ""
        val cleanClient = normalizeClientId(clientId)
        return if (cleanClient.isNotBlank()) {
            "$normalized/u/$cleanClient/manifest.json"
        } else {
            "$normalized/manifest.json"
        }
    }

    fun healthUrl(baseUrl: String = activeServerUrl): String {
        val normalized = normalizeServerUrl(baseUrl)
        return if (normalized.isBlank()) "" else "$normalized/health"
    }

    fun syncUrl(baseUrl: String = activeServerUrl): String {
        val normalized = normalizeServerUrl(baseUrl)
        return if (normalized.isBlank()) "" else "$normalized/sync"
    }

    /**
     * Indica se uma URL de stream/manifesto pertence ao servidor AudioMux configurado
     * (primário ou fallback LAN/Tailscale).
     */
    fun isAudioMuxUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val targetOrigin = extractOrigin(rawUrl) ?: return false
        val primaryOrigin = extractOrigin(serverUrl)
        val fallbackOrigin = extractOrigin(fallbackUrl)
        return targetOrigin == primaryOrigin || targetOrigin == fallbackOrigin
    }

    companion object {
        fun normalizeServerUrl(raw: String): String {
            var value = raw.trim()
            if (value.isBlank()) return ""
            if (value.startsWith("stremio://", ignoreCase = true)) {
                value = "https://" + value.substring("stremio://".length)
            } else if (!value.startsWith("http://", ignoreCase = true) &&
                !value.startsWith("https://", ignoreCase = true)
            ) {
                value = "http://$value"
            }
            value = value.replace(Regex("/u/[^/]+/manifest\\.json(?:\\?.*)?$", RegexOption.IGNORE_CASE), "")
            value = value.replace(Regex("/manifest\\.json(?:\\?.*)?$", RegexOption.IGNORE_CASE), "")
            return value.trimEnd('/')
        }

        fun normalizeClientId(raw: String): String {
            return raw.trim()
                .replace(Regex("[^a-zA-Z0-9_-]"), "")
                .take(48)
        }

        private fun extractOrigin(rawUrl: String): String? {
            if (rawUrl.isBlank()) return null
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase() ?: return null
            val host = uri.host?.lowercase() ?: return null
            val port = when {
                uri.port > 0 -> ":${uri.port}"
                else -> ""
            }
            return "$scheme://$host$port"
        }
    }
}

@Singleton
class AudioMuxConfigStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.audioMuxConfigDataStore

    private object Keys {
        val serverUrl = stringPreferencesKey("server_url")
        val fallbackUrl = stringPreferencesKey("fallback_url")
        val clientId = stringPreferencesKey("client_id")
        val useFallbackAsActive = booleanPreferencesKey("use_fallback_as_active")
        val bufferPreset = stringPreferencesKey("buffer_preset")
        val streamingModeEnabled = booleanPreferencesKey("streaming_mode_enabled")
        val autoPlayNextEpisode = booleanPreferencesKey("auto_play_next_episode")
        val deviceToken = stringPreferencesKey("tv_device_token")
    }

    val config: Flow<AudioMuxConfig> = dataStore.data.map { prefs ->
        val preset = AudioMuxBufferPreset.fromKey(prefs[Keys.bufferPreset])
        val loaded = AudioMuxConfig(
            serverUrl = prefs[Keys.serverUrl].orEmpty(),
            fallbackUrl = prefs[Keys.fallbackUrl].orEmpty(),
            clientId = prefs[Keys.clientId].orEmpty(),
            useFallbackAsActive = prefs[Keys.useFallbackAsActive] ?: false,
            bufferPreset = preset,
            streamingModeEnabled = prefs[Keys.streamingModeEnabled] ?: true,
            autoPlayNextEpisode = prefs[Keys.autoPlayNextEpisode] ?: true,
            deviceToken = prefs[Keys.deviceToken].orEmpty()
        )
        AudioMuxPlaybackBridge.updateBufferPreset(loaded.bufferPreset)
        AudioMuxPlaybackBridge.updateModeFlags(
            isConfigured = loaded.isConfigured,
            streamingMode = loaded.streamingModeEnabled,
            autoPlayNext = loaded.autoPlayNextEpisode
        )
        AudioMuxPlaybackBridge.updateDeviceToken(loaded.deviceToken)
        loaded
    }

    suspend fun current(): AudioMuxConfig = config.first()

    suspend fun save(
        serverUrl: String,
        fallbackUrl: String = "",
        clientId: String = "",
        useFallbackAsActive: Boolean = false,
        bufferPreset: AudioMuxBufferPreset? = null,
        streamingModeEnabled: Boolean? = null,
        autoPlayNextEpisode: Boolean? = null
    ): AudioMuxConfig {
        val normalizedPrimary = AudioMuxConfig.normalizeServerUrl(serverUrl)
        val normalizedFallback = AudioMuxConfig.normalizeServerUrl(fallbackUrl)
        val normalizedClientId = AudioMuxConfig.normalizeClientId(clientId)
        var saved = AudioMuxConfig()
        dataStore.edit { prefs ->
            val resolvedPreset = bufferPreset ?: AudioMuxBufferPreset.fromKey(prefs[Keys.bufferPreset])
            val resolvedStreamingMode = streamingModeEnabled ?: (prefs[Keys.streamingModeEnabled] ?: true)
            val resolvedAutoPlayNext = autoPlayNextEpisode ?: (prefs[Keys.autoPlayNextEpisode] ?: true)
            val existingToken = prefs[Keys.deviceToken].orEmpty()
            saved = AudioMuxConfig(
                serverUrl = normalizedPrimary,
                fallbackUrl = normalizedFallback,
                clientId = normalizedClientId,
                useFallbackAsActive = useFallbackAsActive && normalizedFallback.isNotBlank(),
                bufferPreset = resolvedPreset,
                streamingModeEnabled = resolvedStreamingMode,
                autoPlayNextEpisode = resolvedAutoPlayNext,
                deviceToken = existingToken
            )
            prefs[Keys.serverUrl] = saved.serverUrl
            prefs[Keys.fallbackUrl] = saved.fallbackUrl
            prefs[Keys.clientId] = saved.clientId
            prefs[Keys.useFallbackAsActive] = saved.useFallbackAsActive
            prefs[Keys.bufferPreset] = saved.bufferPreset.key
            prefs[Keys.streamingModeEnabled] = saved.streamingModeEnabled
            prefs[Keys.autoPlayNextEpisode] = saved.autoPlayNextEpisode
        }
        AudioMuxPlaybackBridge.updateBufferPreset(saved.bufferPreset)
        AudioMuxPlaybackBridge.updateModeFlags(
            isConfigured = saved.isConfigured,
            streamingMode = saved.streamingModeEnabled,
            autoPlayNext = saved.autoPlayNextEpisode
        )
        AudioMuxPlaybackBridge.updateDeviceToken(saved.deviceToken)
        return saved
    }

    suspend fun saveDeviceToken(token: String) {
        val clean = token.trim()
        dataStore.edit { prefs ->
            prefs[Keys.deviceToken] = clean
        }
        AudioMuxPlaybackBridge.updateDeviceToken(clean)
    }

    suspend fun saveBufferPreset(preset: AudioMuxBufferPreset): AudioMuxBufferPreset {
        dataStore.edit { prefs ->
            prefs[Keys.bufferPreset] = preset.key
        }
        AudioMuxPlaybackBridge.updateBufferPreset(preset)
        return preset
    }

    suspend fun saveStreamingFlags(
        streamingModeEnabled: Boolean,
        autoPlayNextEpisode: Boolean
    ): AudioMuxConfig {
        var updated = AudioMuxConfig()
        dataStore.edit { prefs ->
            prefs[Keys.streamingModeEnabled] = streamingModeEnabled
            prefs[Keys.autoPlayNextEpisode] = autoPlayNextEpisode
            updated = AudioMuxConfig(
                serverUrl = prefs[Keys.serverUrl].orEmpty(),
                fallbackUrl = prefs[Keys.fallbackUrl].orEmpty(),
                clientId = prefs[Keys.clientId].orEmpty(),
                useFallbackAsActive = prefs[Keys.useFallbackAsActive] ?: false,
                bufferPreset = AudioMuxBufferPreset.fromKey(prefs[Keys.bufferPreset]),
                streamingModeEnabled = streamingModeEnabled,
                autoPlayNextEpisode = autoPlayNextEpisode
            )
        }
        AudioMuxPlaybackBridge.updateModeFlags(
            isConfigured = updated.isConfigured,
            streamingMode = updated.streamingModeEnabled,
            autoPlayNext = updated.autoPlayNextEpisode
        )
        return updated
    }

    suspend fun toggleActiveServer(): AudioMuxConfig {
        var updated = AudioMuxConfig()
        dataStore.edit { prefs ->
            val currentFallback = prefs[Keys.fallbackUrl].orEmpty()
            val nextUseFallback = if (currentFallback.isNotBlank()) {
                !(prefs[Keys.useFallbackAsActive] ?: false)
            } else {
                false
            }
            val preset = AudioMuxBufferPreset.fromKey(prefs[Keys.bufferPreset])
            prefs[Keys.useFallbackAsActive] = nextUseFallback
            updated = AudioMuxConfig(
                serverUrl = prefs[Keys.serverUrl].orEmpty(),
                fallbackUrl = currentFallback,
                clientId = prefs[Keys.clientId].orEmpty(),
                useFallbackAsActive = nextUseFallback,
                bufferPreset = preset
            )
        }
        AudioMuxPlaybackBridge.updateBufferPreset(updated.bufferPreset)
        return updated
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }
}
