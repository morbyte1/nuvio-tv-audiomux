package com.nuvio.tv.audiomux

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionButton
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionRow
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Controles ao vivo na TV conectados aos endpoints de playback em `/api/tv/v1` no `nuvio-audiomux`.
 * Degrada graciosamente quando o servidor é antigo ou exige pareamento, preservando o QR `/sync`.
 */
@Composable
fun AudioMuxLiveControlsDialog(
    onDismiss: () -> Unit,
    onOpenQrSync: () -> Unit,
    onSkipAndHideSource: (() -> Unit)? = null
) {
    val originUrl = AudioMuxPlaybackBridge.activeOriginUrl()
    val hlsToken = AudioMuxPlaybackBridge.activeHlsToken()
    val deviceToken = AudioMuxPlaybackBridge.deviceTokenOrNull()
    val client = AudioMuxPlaybackBridge.tvApiClient
    val scope = rememberCoroutineScope()
    val closeFocus = remember { FocusRequester() }
    val colors = NuvioTheme.colors
    val extendedColors = NuvioTheme.extendedColors

    var isLoading by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var controls by remember { mutableStateOf<AudioMuxTvPlaybackControls?>(null) }
    var needsPairing by remember { mutableStateOf(false) }
    var notSupported by remember { mutableStateOf(false) }

    fun loadControls() {
        if (originUrl == null || hlsToken == null) {
            isLoading = false
            notSupported = true
            statusMessage = "Disponível apenas durante reprodução HLS."
            return
        }
        scope.launch {
            isLoading = true
            when (val res = client.getPlaybackControls(originUrl, hlsToken, deviceToken)) {
                is AudioMuxTvApiResult.Success -> {
                    controls = res.value
                    needsPairing = false
                    notSupported = false
                    statusMessage = null
                }
                AudioMuxTvApiResult.PairingRequired -> {
                    needsPairing = true
                    statusMessage = "Pareie esta TV em Configurações → Servidor de Mídia para usar controles remotos."
                }
                AudioMuxTvApiResult.NotSupported -> {
                    notSupported = true
                    statusMessage = "Seu servidor ainda não suporta controles diretos da TV. Use o QR /sync."
                }
                is AudioMuxTvApiResult.Error -> {
                    statusMessage = res.messagePtBr
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        closeFocus.requestFocusAfterFrames()
        loadControls()
    }

    fun applySync(delta: Double? = null, auto: Boolean = false) {
        if (originUrl == null || hlsToken == null) return
        scope.launch {
            statusMessage = if (auto) "Executando Auto-Sync no servidor..." else "Ajustando sincronia..."
            when (val res = client.adjustSync(originUrl, hlsToken, deviceToken, deltaSeconds = delta, autoSync = auto)) {
                is AudioMuxTvApiResult.Success -> {
                    val nextOffset = res.value
                    if (nextOffset != null && controls != null) {
                        controls = controls?.copy(audioOffsetSeconds = nextOffset)
                    }
                    statusMessage = if (auto) {
                        val off = nextOffset ?: 0.0
                        if (kotlin.math.abs(off) < 0.05) {
                            "Auto-Sync concluído — áudio alinhado."
                        } else {
                            String.format(Locale.US, "Auto-Sync concluído (%.2fs).", off)
                        }
                    } else {
                        String.format(Locale.US, "Offset aplicado: %.2fs", nextOffset ?: 0.0)
                    }
                }
                AudioMuxTvApiResult.PairingRequired -> statusMessage = "Pareamento necessário nas configurações."
                AudioMuxTvApiResult.NotSupported -> statusMessage = "Servidor não suporta ajuste direto."
                is AudioMuxTvApiResult.Error -> statusMessage = res.messagePtBr
            }
        }
    }

    fun applyAudioProfile(vocalClarity: String? = null, downmix: String? = null) {
        if (originUrl == null || hlsToken == null) return
        scope.launch {
            when (
                val res = client.updateAudioProfile(
                    originUrl,
                    hlsToken,
                    deviceToken,
                    vocalClarityMode = vocalClarity,
                    downmixMode = downmix
                )
            ) {
                is AudioMuxTvApiResult.Success -> {
                    controls = controls?.copy(
                        vocalClarityMode = vocalClarity ?: controls!!.vocalClarityMode,
                        downmixMode = downmix ?: controls!!.downmixMode
                    )
                    statusMessage = "Perfil de áudio atualizado ao vivo."
                }
                AudioMuxTvApiResult.PairingRequired -> statusMessage = "Pareamento necessário."
                AudioMuxTvApiResult.NotSupported -> statusMessage = "Recurso não suportado neste servidor."
                is AudioMuxTvApiResult.Error -> statusMessage = res.messagePtBr
            }
        }
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = "Controles do servidor",
        subtitle = "Ajuste sincronia, áudio, legenda ou bloqueie fonte ruim direto da TV."
    ) {
        if (isLoading) {
            Text(
                text = "Carregando controles da reprodução...",
                style = MaterialTheme.typography.bodyMedium,
                color = extendedColors.textSecondary
            )
        } else if (controls != null && !needsPairing && !notSupported) {
            val active = controls!!
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "Sincronia de áudio: %.2fs", active.audioOffsetSeconds),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.TextPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsDialogActionButton(text = "-0,5s", onClick = { applySync(delta = -0.5) })
                    SettingsDialogActionButton(text = "-0,25s", onClick = { applySync(delta = -0.25) })
                    SettingsDialogActionButton(text = "+0,25s", onClick = { applySync(delta = 0.25) })
                    SettingsDialogActionButton(text = "+0,5s", onClick = { applySync(delta = 0.5) })
                    SettingsDialogActionButton(text = "Auto-Sync", primary = true, onClick = { applySync(auto = true) })
                }

                Text(
                    text = "Clareza vocal: ${active.vocalClarityMode} • Downmix: ${active.downmixMode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsDialogActionButton(
                        text = "Voz: Off",
                        primary = active.vocalClarityMode == "off",
                        onClick = { applyAudioProfile(vocalClarity = "off") }
                    )
                    SettingsDialogActionButton(
                        text = "Voz: Sutil",
                        primary = active.vocalClarityMode == "subtle",
                        onClick = { applyAudioProfile(vocalClarity = "subtle") }
                    )
                    SettingsDialogActionButton(
                        text = "Voz: Média",
                        primary = active.vocalClarityMode == "medium",
                        onClick = { applyAudioProfile(vocalClarity = "medium") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsDialogActionButton(
                        text = "Cinema",
                        primary = active.downmixMode == "cinema_balanced",
                        onClick = { applyAudioProfile(downmix = "cinema_balanced") }
                    )
                    SettingsDialogActionButton(
                        text = "Foco Vocal",
                        primary = active.downmixMode == "vocal_focus",
                        onClick = { applyAudioProfile(downmix = "vocal_focus") }
                    )
                    SettingsDialogActionButton(
                        text = "Padrão",
                        primary = active.downmixMode == "standard",
                        onClick = { applyAudioProfile(downmix = "standard") }
                    )
                }

                if (active.audioTracks.size > 1) {
                    Text(
                        text = "Trocar dublagem PT-BR",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        active.audioTracks.take(3).forEach { track ->
                            SettingsDialogActionButton(
                                text = track.label.take(18),
                                onClick = {
                                    scope.launch {
                                        val res = client.switchAudio(originUrl!!, hlsToken!!, deviceToken, track.audioKey)
                                        statusMessage = if (res is AudioMuxTvApiResult.Success) {
                                            "Áudio trocado para ${track.label}."
                                        } else {
                                            "Não foi possível trocar a faixa."
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsDialogActionButton(
                        text = "Próxima legenda",
                        onClick = {
                            scope.launch {
                                val res = client.nextSubtitle(originUrl!!, hlsToken!!, deviceToken)
                                statusMessage = if (res is AudioMuxTvApiResult.Success) {
                                    "Legenda avançada no servidor."
                                } else {
                                    "Nenhuma legenda alternativa disponível."
                                }
                            }
                        }
                    )
                    SettingsDialogActionButton(
                        text = "Bloquear fonte ruim",
                        destructive = true,
                        onClick = {
                            scope.launch {
                                client.blockCurrentSource(originUrl!!, hlsToken!!, deviceToken)
                                onDismiss()
                                onSkipAndHideSource?.invoke()
                            }
                        }
                    )
                }
            }
        }

        statusMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = extendedColors.textSecondary
            )
        }

        SettingsDialogActionRow {
            SettingsDialogActionButton(
                text = "QR /sync",
                onClick = {
                    onDismiss()
                    onOpenQrSync()
                }
            )
            if (onSkipAndHideSource != null) {
                SettingsDialogActionButton(
                    text = "Pular e ocultar",
                    onClick = {
                        onDismiss()
                        onSkipAndHideSource()
                    }
                )
            }
            SettingsDialogActionButton(
                text = "Fechar",
                primary = true,
                onClick = onDismiss,
                modifier = Modifier.focusRequester(closeFocus)
            )
        }
    }
}
