package com.nuvio.tv.audiomux

import com.nuvio.tv.data.local.AddonPreferences
import com.nuvio.tv.domain.repository.AddonRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Garante que o addon do servidor AudioMux esteja registrado automaticamente
 * no motor interno (`AddonRepository`) sem exigir telas multi-addon.
 *
 * Preserva addons de catálogo (como Cinemeta) porque o `/manifest.json` do
 * `nuvio-audiomux` declara `catalogs: []` e depende deles para Home/Busca.
 */
@Singleton
class AudioMuxBootstrap @Inject constructor(
    val configStore: AudioMuxConfigStore,
    val healthClient: AudioMuxHealthClient,
    private val addonRepository: AddonRepository,
    private val addonPreferences: AddonPreferences
) {
    /**
     * Salva a configuração e sincroniza o único endpoint AudioMux registrado no motor interno.
     */
    suspend fun saveAndRegisterServer(
        serverUrl: String,
        fallbackUrl: String,
        clientId: String,
        useFallbackAsActive: Boolean
    ): AudioMuxConfig {
        val previous = configStore.current()
        val updated = configStore.save(
            serverUrl = serverUrl,
            fallbackUrl = fallbackUrl,
            clientId = clientId,
            useFallbackAsActive = useFallbackAsActive
        )
        syncAddonRegistration(previous = previous, current = updated)
        return updated
    }

    /**
     * Alterna entre URL primária (LAN) e alternativa (Tailscale/HTTPS) e re-registra o addon.
     */
    suspend fun toggleServerEndpoint(): AudioMuxConfig {
        val previous = configStore.current()
        val updated = configStore.toggleActiveServer()
        if (updated.activeServerUrl != previous.activeServerUrl) {
            syncAddonRegistration(previous = previous, current = updated)
        }
        return updated
    }

    private suspend fun syncAddonRegistration(previous: AudioMuxConfig, current: AudioMuxConfig) {
        val nextManifestUrl = current.manifestUrl()
        if (nextManifestUrl.isBlank()) return

        val oldUrls = addonPreferences.installedAddonUrls.first()
        val candidatesToRemove = oldUrls.filter { url ->
            val belongsToOldConfig = previous.isAudioMuxUrl(url)
            val belongsToNewConfig = current.isAudioMuxUrl(url)
            val sameManifest = normalizeCompare(url) == normalizeCompare(nextManifestUrl)
            (belongsToOldConfig || belongsToNewConfig) && !sameManifest
        }

        candidatesToRemove.forEach { oldUrl ->
            runCatching { addonRepository.removeAddon(oldUrl) }
        }

        runCatching { addonRepository.addAddon(nextManifestUrl) }
        runCatching { addonRepository.setAddonEnabled(nextManifestUrl, true) }
    }

    private fun normalizeCompare(url: String): String {
        return url.trim()
            .removeSuffix("/manifest.json")
            .trimEnd('/')
            .lowercase()
    }
}
