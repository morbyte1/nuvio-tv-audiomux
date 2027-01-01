package com.nuvio.tv.audiomux

import com.nuvio.tv.core.profile.OfflinePinStore
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.ProfileLockStateDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orquestra sincronização leve entre os perfis/PIN locais da TV e o servidor
 * `nuvio-audiomux` (`/api/tv/v1/account-sync/merge`), sem exigir SimKL, MDBList ou Trakt.
 */
@Singleton
class AudioMuxAccountSyncEngine @Inject constructor(
    private val configStore: AudioMuxConfigStore,
    private val profileManager: ProfileManager,
    private val offlinePinStore: OfflinePinStore,
    private val profileLockStateDataStore: ProfileLockStateDataStore
) {
    private val client = AudioMuxAccountSyncClient()
    private val _lastSyncSummary = MutableStateFlow<String?>(null)
    val lastSyncSummary: StateFlow<String?> = _lastSyncSummary.asStateFlow()

    suspend fun syncNow(): String {
        val config = configStore.current()
        if (!config.isConfigured) {
            return "Configure primeiro o servidor AudioMux."
        }
        val now = System.currentTimeMillis()
        val localProfiles = profileManager.profiles.value.map { profile ->
            val hashRecord = offlinePinStore.exportHashRecord(profile.id)
            AudioMuxSyncProfile(
                id = profile.id,
                name = profile.name,
                avatarId = profile.avatarId,
                avatarColorHex = profile.avatarColorHex,
                usesPrimaryAddons = profile.usesPrimaryAddons,
                pinEnabled = hashRecord != null,
                pinHashRecord = hashRecord,
                updatedAt = now
            )
        }
        val localSnapshot = AudioMuxAccountSnapshot(
            updatedAt = now,
            profiles = localProfiles
        )
        return when (
            val result = client.mergeSnapshot(
                serverUrl = config.activeServerUrl,
                deviceToken = config.deviceToken.ifBlank { null },
                localSnapshot = localSnapshot
            )
        ) {
            is AudioMuxTvApiResult.Success -> {
                val merged = result.value
                applyRemotePinStates(merged.profiles)
                val summary = "Sincronizado (revisão #${merged.revision}, ${merged.profiles.size} perfil(is))."
                _lastSyncSummary.value = summary
                summary
            }
            AudioMuxTvApiResult.PairingRequired -> {
                "Pareie a TV em Servidor AudioMux para sincronizar."
            }
            AudioMuxTvApiResult.NotSupported -> {
                "Atualize o servidor AudioMux para ativar sincronização própria."
            }
            is AudioMuxTvApiResult.Error -> result.messagePtBr
        }
    }

    private suspend fun applyRemotePinStates(profiles: List<AudioMuxSyncProfile>) {
        if (profiles.isEmpty()) return
        val lockUpdates = LinkedHashMap<Int, Boolean>()
        profiles.forEach { profile ->
            if (profile.pinEnabled && !profile.pinHashRecord.isNullOrBlank()) {
                val imported = offlinePinStore.importHashRecord(profile.id, profile.pinHashRecord)
                if (imported) {
                    lockUpdates[profile.id] = true
                }
            } else if (!profile.pinEnabled && offlinePinStore.hasPin(profile.id)) {
                offlinePinStore.forget(profile.id)
                lockUpdates[profile.id] = false
            }
        }
        if (lockUpdates.isNotEmpty()) {
            profileLockStateDataStore.replaceAll(lockUpdates)
        }
    }
}
