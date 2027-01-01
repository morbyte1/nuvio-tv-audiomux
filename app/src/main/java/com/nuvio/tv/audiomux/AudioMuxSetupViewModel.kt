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
    val loaded: Boolean = false,
    val isTesting: Boolean = false,
    val isSaving: Boolean = false,
    val healthStatus: AudioMuxHealthStatus? = null,
    val feedbackMessage: String? = null,
    val feedbackIsError: Boolean = false
)

@HiltViewModel
class AudioMuxSetupViewModel @Inject constructor(
    private val bootstrap: AudioMuxBootstrap
) : ViewModel() {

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
                    loaded = true
                )
            }
            if (saved.isConfigured) {
                testConnectionInternal(saved.activeServerUrl)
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
        _uiState.update {
            it.copy(
                isTesting = false,
                healthStatus = status,
                feedbackMessage = status.summaryPtBr(),
                feedbackIsError = !status.online
            )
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
                    feedbackMessage = "Informe a URL do servidor AudioMux (ex.: http://192.168.1.50:7000).",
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
