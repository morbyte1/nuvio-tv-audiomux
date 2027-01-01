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
    val useFallbackAsActive: Boolean = false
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
    }

    val config: Flow<AudioMuxConfig> = dataStore.data.map { prefs ->
        AudioMuxConfig(
            serverUrl = prefs[Keys.serverUrl].orEmpty(),
            fallbackUrl = prefs[Keys.fallbackUrl].orEmpty(),
            clientId = prefs[Keys.clientId].orEmpty(),
            useFallbackAsActive = prefs[Keys.useFallbackAsActive] ?: false
        )
    }

    suspend fun current(): AudioMuxConfig = config.first()

    suspend fun save(
        serverUrl: String,
        fallbackUrl: String = "",
        clientId: String = "",
        useFallbackAsActive: Boolean = false
    ): AudioMuxConfig {
        val sanitized = AudioMuxConfig(
            serverUrl = AudioMuxConfig.normalizeServerUrl(serverUrl),
            fallbackUrl = AudioMuxConfig.normalizeServerUrl(fallbackUrl),
            clientId = AudioMuxConfig.normalizeClientId(clientId),
            useFallbackAsActive = useFallbackAsActive && fallbackUrl.isNotBlank()
        )
        dataStore.edit { prefs ->
            prefs[Keys.serverUrl] = sanitized.serverUrl
            prefs[Keys.fallbackUrl] = sanitized.fallbackUrl
            prefs[Keys.clientId] = sanitized.clientId
            prefs[Keys.useFallbackAsActive] = sanitized.useFallbackAsActive
        }
        return sanitized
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
            prefs[Keys.useFallbackAsActive] = nextUseFallback
            updated = AudioMuxConfig(
                serverUrl = prefs[Keys.serverUrl].orEmpty(),
                fallbackUrl = currentFallback,
                clientId = prefs[Keys.clientId].orEmpty(),
                useFallbackAsActive = nextUseFallback
            )
        }
        return updated
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }
}
