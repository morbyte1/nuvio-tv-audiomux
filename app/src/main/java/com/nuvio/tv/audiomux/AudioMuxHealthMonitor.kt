package com.nuvio.tv.audiomux

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Monitor compartilhado de disponibilidade do servidor AudioMux.
 * Mantém um único estado entre MainActivity, Configurações e Painel de Fontes,
 * evitando falso indicador "Offline" na abertura do app.
 */
@Singleton
class AudioMuxHealthMonitor @Inject constructor(
    private val configStore: AudioMuxConfigStore,
    private val healthClient: AudioMuxHealthClient
) {
    val status: StateFlow<AudioMuxHealthStatus?> = sharedStatus

    suspend fun refreshIfConfigured(force: Boolean = false): AudioMuxHealthStatus? {
        val config = configStore.current()
        if (!config.isConfigured) {
            sharedStatus.value = null
            return null
        }
        val primary = config.activeServerUrl
        val fallback = if (config.useFallbackAsActive) config.serverUrl else config.fallbackUrl
        val now = System.currentTimeMillis()
        val current = sharedStatus.value
        if (!force && current != null && current.online && now - lastCheckedAtMs < FRESH_TTL_MS) {
            return current
        }
        val primaryStatus = healthClient.check(primary)
        val resolved = if (!primaryStatus.online && fallback.isNotBlank() && fallback != primary) {
            val fbStatus = healthClient.check(fallback)
            if (fbStatus.online) fbStatus else primaryStatus
        } else {
            primaryStatus
        }
        publish(resolved, now)
        return resolved
    }

    fun updateObserved(health: AudioMuxHealthStatus) {
        publish(health, System.currentTimeMillis())
    }

    fun markObservedOnline(serverUrl: String) {
        markObservedOnlineShared(serverUrl, System.currentTimeMillis())
    }

    companion object {
        internal const val FRESH_TTL_MS = 20_000L
        private val sharedStatus = MutableStateFlow<AudioMuxHealthStatus?>(null)

        @Volatile
        private var lastCheckedAtMs: Long = 0L

        fun sharedStatusFlow(): StateFlow<AudioMuxHealthStatus?> = sharedStatus.asStateFlow()

        fun currentSharedStatus(): AudioMuxHealthStatus? = sharedStatus.value

        fun publish(health: AudioMuxHealthStatus, nowMs: Long = System.currentTimeMillis()) {
            lastCheckedAtMs = nowMs
            sharedStatus.value = health
        }

        fun markObservedOnlineShared(serverUrl: String, nowMs: Long = System.currentTimeMillis()) {
            val normalized = AudioMuxConfig.normalizeServerUrl(serverUrl)
            if (normalized.isBlank()) return
            val existing = sharedStatus.value
            lastCheckedAtMs = nowMs
            sharedStatus.value = if (existing != null && existing.online && existing.checkedUrl == normalized) {
                existing
            } else {
                AudioMuxHealthStatus(
                    online = true,
                    ok = true,
                    status = "ok",
                    ffmpegAvailable = existing?.ffmpegAvailable ?: true,
                    ffprobeAvailable = existing?.ffprobeAvailable ?: true,
                    activeHlsJobs = existing?.activeHlsJobs ?: 0,
                    completedCaches = existing?.completedCaches ?: 0,
                    cacheDiskMb = existing?.cacheDiskMb ?: 0.0,
                    cacheRamMb = existing?.cacheRamMb ?: 0.0,
                    diskFreeMb = existing?.diskFreeMb ?: 0.0,
                    diskTotalMb = existing?.diskTotalMb ?: 0.0,
                    checkedUrl = normalized
                )
            }
        }

        internal fun resetForTest() {
            lastCheckedAtMs = 0L
            sharedStatus.value = null
        }

        fun shouldDisplayStatusBadge(health: AudioMuxHealthStatus?, showOnlyWhenOffline: Boolean): Boolean {
            if (health == null) return false
            return if (showOnlyWhenOffline) !health.online else true
        }
    }
}
