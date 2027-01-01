package com.nuvio.tv.audiomux

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AudioMuxSetupUiState(
    val serverUrl: String = "",
    val fallbackUrl: String = "",
    val clientId: String = "",
    val useFallbackAsActive: Boolean = false,
    val bufferPreset: AudioMuxBufferPreset = AudioMuxBufferPreset.DEFAULT,
    val streamingModeEnabled: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val tvApiSupported: Boolean = false,
    val tvApiPairingRequired: Boolean = false,
    val tvApiPaired: Boolean = false,
    val pairingCode: String? = null,
    val deviceProfile: AudioMuxTvDeviceProfile? = null,
    val readyCachesCount: Int? = null,
    val loaded: Boolean = false,
    val isTesting: Boolean = false,
    val isSaving: Boolean = false,
    val healthStatus: AudioMuxHealthStatus? = null,
    val feedbackMessage: String? = null,
    val feedbackIsError: Boolean = false
)

@HiltViewModel
class AudioMuxSetupViewModel @Inject constructor(
    private val bootstrap: AudioMuxBootstrap,
    private val accountSyncEngine: AudioMuxAccountSyncEngine
) : ViewModel() {

    suspend fun syncAccountNow(): String = accountSyncEngine.syncNow()

    private val _uiState = MutableStateFlow(AudioMuxSetupUiState())
    val uiState: StateFlow<AudioMuxSetupUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = bootstrap.configStore.current()
            _uiState.update {
                it.copy(
                    serverUrl = saved.serverUrl,
                    fallbackUrl = saved.fallbackUrl,
                    clientId = saved.clientId,
                    useFallbackAsActive = saved.useFallbackAsActive,
                    bufferPreset = saved.bufferPreset,
                    streamingModeEnabled = saved.streamingModeEnabled,
                    autoPlayNextEpisode = saved.autoPlayNextEpisode,
                    tvApiPaired = saved.deviceToken.isNotBlank(),
                    loaded = true
                )
            }
            if (saved.isConfigured) {
                testConnectionInternal(saved.activeServerUrl)
                refreshTvApiState(saved.activeServerUrl, saved.clientId, saved.deviceToken)
            }
        }
    }

    fun onServerUrlChanged(value: String) {
        _uiState.update { it.copy(serverUrl = value, feedbackMessage = null) }
    }

    fun onFallbackUrlChanged(value: String) {
        _uiState.update { it.copy(fallbackUrl = value, feedbackMessage = null) }
    }

    fun onClientIdChanged(value: String) {
        _uiState.update { it.copy(clientId = value, feedbackMessage = null) }
    }

    fun onBufferPresetSelected(preset: AudioMuxBufferPreset) {
        viewModelScope.launch {
            val saved = bootstrap.configStore.saveBufferPreset(preset)
            _uiState.update {
                it.copy(
                    bufferPreset = saved,
                    feedbackMessage = "Buffer definido para ${saved.labelPtBr} (${saved.summaryPtBr}).",
                    feedbackIsError = false
                )
            }
        }
    }

    fun onToggleStreamingMode() {
        val state = _uiState.value
        val next = !state.streamingModeEnabled
        viewModelScope.launch {
            val saved = bootstrap.configStore.saveStreamingFlags(
                streamingModeEnabled = next,
                autoPlayNextEpisode = state.autoPlayNextEpisode
            )
            _uiState.update {
                it.copy(
                    streamingModeEnabled = saved.streamingModeEnabled,
                    autoPlayNextEpisode = saved.autoPlayNextEpisode,
                    feedbackMessage = if (next) {
                        "Modo Streaming ativo: escolhe a melhor fonte automaticamente."
                    } else {
                        "Modo manual ativo: exibe a lista de fontes antes de reproduzir."
                    },
                    feedbackIsError = false
                )
            }
        }
    }

    fun onToggleAutoPlayNextEpisode() {
        val state = _uiState.value
        val next = !state.autoPlayNextEpisode
        viewModelScope.launch {
            val saved = bootstrap.configStore.saveStreamingFlags(
                streamingModeEnabled = state.streamingModeEnabled,
                autoPlayNextEpisode = next
            )
            _uiState.update {
                it.copy(
                    streamingModeEnabled = saved.streamingModeEnabled,
                    autoPlayNextEpisode = saved.autoPlayNextEpisode,
                    feedbackMessage = if (next) {
                        "Auto-play do próximo episódio ativado para maratonas."
                    } else {
                        "Auto-play do próximo episódio desativado."
                    },
                    feedbackIsError = false
                )
            }
        }
    }

    fun testConnection() {
        val state = _uiState.value
        val target = if (state.useFallbackAsActive && state.fallbackUrl.isNotBlank()) {
            state.fallbackUrl
        } else {
            state.serverUrl.ifBlank { state.fallbackUrl }
        }
        viewModelScope.launch { testConnectionInternal(target) }
    }

    private suspend fun testConnectionInternal(targetUrl: String) {
        _uiState.update { it.copy(isTesting = true, feedbackMessage = null) }
        val status = bootstrap.healthClient.check(targetUrl)
        AudioMuxHealthMonitor.publish(status)
        _uiState.update {
            it.copy(
                isTesting = false,
                healthStatus = status,
                feedbackMessage = status.summaryPtBr(),
                feedbackIsError = !status.online
            )
        }
    }

    private suspend fun refreshTvApiState(targetUrl: String, clientId: String, deviceToken: String?) {
        val capRes = AudioMuxPlaybackBridge.tvApiClient.getCapabilities(targetUrl)
        when (capRes) {
            is AudioMuxTvApiResult.Success -> {
                val cap = capRes.value
                _uiState.update {
                    it.copy(
                        tvApiSupported = true,
                        tvApiPairingRequired = cap.pairingRequired,
                        tvApiPaired = !deviceToken.isNullOrBlank()
                    )
                }
                if (!cap.pairingRequired || !deviceToken.isNullOrBlank()) {
                    loadDeviceProfileAndCaches(targetUrl, clientId, deviceToken)
                }
            }
            AudioMuxTvApiResult.NotSupported -> {
                _uiState.update { it.copy(tvApiSupported = false, deviceProfile = null, readyCachesCount = null) }
            }
            else -> Unit
        }
    }

    private suspend fun loadDeviceProfileAndCaches(targetUrl: String, clientId: String, deviceToken: String?) {
        val profileRes = AudioMuxPlaybackBridge.tvApiClient.getProfile(targetUrl, clientId, deviceToken)
        if (profileRes is AudioMuxTvApiResult.Success) {
            _uiState.update { it.copy(deviceProfile = profileRes.value) }
        } else if (profileRes is AudioMuxTvApiResult.PairingRequired) {
            _uiState.update { it.copy(tvApiPairingRequired = true, tvApiPaired = false) }
            return
        }
        val cachesRes = AudioMuxPlaybackBridge.tvApiClient.listCaches(targetUrl, deviceToken)
        if (cachesRes is AudioMuxTvApiResult.Success) {
            _uiState.update { it.copy(readyCachesCount = cachesRes.value.size) }
        }
    }

    fun startTvPairing() {
        val state = _uiState.value
        val target = if (state.useFallbackAsActive && state.fallbackUrl.isNotBlank()) {
            state.fallbackUrl
        } else {
            state.serverUrl.ifBlank { state.fallbackUrl }
        }
        viewModelScope.launch {
            when (val res = AudioMuxPlaybackBridge.tvApiClient.startPairing(target)) {
                is AudioMuxTvApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            pairingCode = res.value.code,
                            feedbackMessage = "Aprove o código ${res.value.code} no painel web do servidor e depois toque em Verificar.",
                            feedbackIsError = false
                        )
                    }
                }
                is AudioMuxTvApiResult.Error -> {
                    _uiState.update { it.copy(feedbackMessage = res.messagePtBr, feedbackIsError = true) }
                }
                else -> Unit
            }
        }
    }

    fun checkTvPairing() {
        val state = _uiState.value
        val code = state.pairingCode ?: return
        val target = if (state.useFallbackAsActive && state.fallbackUrl.isNotBlank()) {
            state.fallbackUrl
        } else {
            state.serverUrl.ifBlank { state.fallbackUrl }
        }
        viewModelScope.launch {
            when (val res = AudioMuxPlaybackBridge.tvApiClient.pollPairing(target, code)) {
                is AudioMuxTvApiResult.Success -> {
                    when (val poll = res.value) {
                        is AudioMuxTvPairingPoll.Approved -> {
                            bootstrap.configStore.saveDeviceToken(poll.token)
                            _uiState.update {
                                it.copy(
                                    tvApiPaired = true,
                                    pairingCode = null,
                                    feedbackMessage = "TV pareada com sucesso!",
                                    feedbackIsError = false
                                )
                            }
                            loadDeviceProfileAndCaches(target, state.clientId, poll.token)
                        }
                        AudioMuxTvPairingPoll.Pending -> {
                            _uiState.update {
                                it.copy(
                                    feedbackMessage = "Código $code ainda aguarda aprovação no painel web.",
                                    feedbackIsError = false
                                )
                            }
                        }
                        AudioMuxTvPairingPoll.Expired -> {
                            _uiState.update {
                                it.copy(
                                    pairingCode = null,
                                    feedbackMessage = "Código expirado. Gere um novo código.",
                                    feedbackIsError = true
                                )
                            }
                        }
                    }
                }
                is AudioMuxTvApiResult.Error -> {
                    _uiState.update { it.copy(feedbackMessage = res.messagePtBr, feedbackIsError = true) }
                }
                else -> Unit
            }
        }
    }

    fun updateRemoteProfile(
        allowedResolutions: List<String>? = null,
        smartPlayEnabled: Boolean? = null,
        includeOriginalTracks: Boolean? = null,
        twoUsersMode: Boolean? = null
    ) {
        val state = _uiState.value
        val target = if (state.useFallbackAsActive && state.fallbackUrl.isNotBlank()) {
            state.fallbackUrl
        } else {
            state.serverUrl.ifBlank { state.fallbackUrl }
        }
        viewModelScope.launch {
            val token = bootstrap.configStore.current().deviceToken.takeIf { it.isNotBlank() }
            when (
                val res = AudioMuxPlaybackBridge.tvApiClient.updateProfile(
                    serverUrl = target,
                    clientId = state.clientId,
                    deviceToken = token,
                    allowedResolutions = allowedResolutions,
                    smartPlayEnabled = smartPlayEnabled,
                    includeOriginalTracks = includeOriginalTracks,
                    twoUsersMode = twoUsersMode
                )
            ) {
                is AudioMuxTvApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            deviceProfile = res.value,
                            feedbackMessage = "Perfil da TV atualizado no servidor.",
                            feedbackIsError = false
                        )
                    }
                }
                AudioMuxTvApiResult.PairingRequired -> {
                    _uiState.update {
                        it.copy(
                            tvApiPairingRequired = true,
                            tvApiPaired = false,
                            feedbackMessage = "Pareamento necessário para alterar o perfil.",
                            feedbackIsError = true
                        )
                    }
                }
                is AudioMuxTvApiResult.Error -> {
                    _uiState.update { it.copy(feedbackMessage = res.messagePtBr, feedbackIsError = true) }
                }
                AudioMuxTvApiResult.NotSupported -> Unit
            }
        }
    }

    fun toggleActiveEndpoint() {
        viewModelScope.launch {
            val state = _uiState.value
            if (state.fallbackUrl.isBlank()) return@launch
            val nextUseFallback = !state.useFallbackAsActive
            val saved = bootstrap.saveAndRegisterServer(
                serverUrl = state.serverUrl,
                fallbackUrl = state.fallbackUrl,
                clientId = state.clientId,
                useFallbackAsActive = nextUseFallback
            )
            _uiState.update {
                it.copy(
                    serverUrl = saved.serverUrl,
                    fallbackUrl = saved.fallbackUrl,
                    clientId = saved.clientId,
                    useFallbackAsActive = saved.useFallbackAsActive
                )
            }
            testConnectionInternal(saved.activeServerUrl)
        }
    }

    fun saveAndConnect(onConnected: () -> Unit) {
        val state = _uiState.value
        val normalizedPrimary = AudioMuxConfig.normalizeServerUrl(state.serverUrl)
        val normalizedFallback = AudioMuxConfig.normalizeServerUrl(state.fallbackUrl)
        if (normalizedPrimary.isBlank() && normalizedFallback.isBlank()) {
            _uiState.update {
                it.copy(
                    feedbackMessage = "Informe a URL do servidor (ex.: http://192.168.1.50:7000).",
                    feedbackIsError = true
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, feedbackMessage = null) }
            val saved = bootstrap.saveAndRegisterServer(
                serverUrl = normalizedPrimary,
                fallbackUrl = normalizedFallback,
                clientId = state.clientId,
                useFallbackAsActive = state.useFallbackAsActive
            )
            val status = bootstrap.healthClient.check(saved.activeServerUrl)
            _uiState.update {
                it.copy(
                    serverUrl = saved.serverUrl,
                    fallbackUrl = saved.fallbackUrl,
                    clientId = saved.clientId,
                    useFallbackAsActive = saved.useFallbackAsActive,
                    isSaving = false,
                    healthStatus = status,
                    feedbackMessage = if (status.online) {
                        "Conectado e addon registrado! ${status.summaryPtBr()}"
                    } else {
                        "Configuração salva, mas o servidor não respondeu agora: ${status.summaryPtBr()}"
                    },
                    feedbackIsError = !status.online
                )
            }
            onConnected()
        }
    }
}
