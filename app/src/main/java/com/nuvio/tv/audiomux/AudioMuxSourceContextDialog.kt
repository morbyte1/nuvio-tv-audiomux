package com.nuvio.tv.audiomux

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionButton
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionRow
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.launch

/**
 * Menu de contexto aberto pelo botão Menu (3 tracinhos) ou pressionar e segurar
 * em um resultado de fonte AudioMux.
 * Oferece: Preparar para cache, Excluir do cache e Bloquear combinação.
 */
@Composable
fun AudioMuxSourceContextDialog(
    item: AudioMuxClassifiedStream,
    canonicalId: String?,
    contentType: String?,
    serverUrl: String,
    profileId: String? = null,
    onDismiss: () -> Unit,
    onBlockedOrHidden: (String) -> Unit,
    onCacheDeleted: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }
    val hlsToken = remember(item.stream.url) {
        AudioMuxTvApiClient.extractHlsTokenFromUrl(item.stream.url)
    }
    val isCached = item.category == AudioMuxStreamCategory.CACHE
    val showPrepareCache = !isCached
    val showDeleteCache = isCached && hlsToken != null
    val deviceToken = AudioMuxPlaybackBridge.deviceTokenOrNull()
    val client = AudioMuxPlaybackBridge.tvApiClient
    val cleanTitle = remember(item) {
        item.stream.name?.trim().orEmpty().ifBlank { item.category.labelPtBr }
    }

    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        firstFocus.requestFocusAfterFrames()
    }

    fun mapApiFailure(res: AudioMuxTvApiResult<*>): String = when (res) {
        AudioMuxTvApiResult.PairingRequired -> "Pareie a TV nas configurações do AudioMux para usar esta opção."
        AudioMuxTvApiResult.NotSupported -> "Atualize o servidor AudioMux para suportar esta opção."
        is AudioMuxTvApiResult.Error -> res.messagePtBr
        is AudioMuxTvApiResult.Success<*> -> ""
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = "Opções da fonte",
        subtitle = cleanTitle,
        suppressFirstKeyUp = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showPrepareCache) {
                SettingsDialogActionButton(
                    text = "Preparar para cache",
                    primary = true,
                    enabled = !busy,
                    onClick = {
                        val targetId = canonicalId?.trim().orEmpty()
                        if (serverUrl.isBlank() || targetId.isBlank()) {
                            feedback = "Identificador do título indisponível para pré-aquecer."
                            return@SettingsDialogActionButton
                        }
                        scope.launch {
                            busy = true
                            feedback = "Enviando para a fila de cache..."
                            val res = client.prewarmTitle(
                                serverUrl = serverUrl,
                                deviceToken = deviceToken,
                                canonicalId = targetId,
                                contentType = contentType ?: "movie",
                                episodesAhead = 0,
                                profileId = profileId,
                                hlsToken = hlsToken
                            )
                            busy = false
                            feedback = if (res is AudioMuxTvApiResult.Success) {
                                "Adicionado à fila de cache do servidor."
                            } else {
                                mapApiFailure(res)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(firstFocus)
                )
            }

            if (showDeleteCache && hlsToken != null) {
                SettingsDialogActionButton(
                    text = "Excluir do cache",
                    destructive = true,
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            feedback = "Removendo cache no servidor..."
                            val res = client.deleteCacheForSource(
                                serverUrl = serverUrl,
                                hlsToken = hlsToken,
                                deviceToken = deviceToken
                            )
                            busy = false
                            when (res) {
                                is AudioMuxTvApiResult.Success -> {
                                    if (res.value) {
                                        feedback = "Cache desta fonte removido."
                                        onCacheDeleted()
                                    } else {
                                        feedback = "Esta fonte não possui cache salvo."
                                    }
                                }
                                else -> feedback = mapApiFailure(res)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (!showPrepareCache) Modifier.focusRequester(firstFocus) else Modifier)
                )
            }

            SettingsDialogActionButton(
                text = if (hlsToken != null) "Bloquear combinação" else "Ocultar nesta sessão",
                destructive = true,
                enabled = !busy,
                onClick = {
                    val url = item.stream.url?.trim().orEmpty()
                    if (hlsToken == null) {
                        if (url.isNotBlank()) onBlockedOrHidden(url)
                        onDismiss()
                        return@SettingsDialogActionButton
                    }
                    scope.launch {
                        busy = true
                        feedback = "Bloqueando combinação no servidor..."
                        val res = client.blockCurrentSource(
                            serverUrl = serverUrl,
                            hlsToken = hlsToken,
                            deviceToken = deviceToken
                        )
                        busy = false
                        if (res is AudioMuxTvApiResult.Success) {
                            if (url.isNotBlank()) onBlockedOrHidden(url)
                            onDismiss()
                        } else {
                            feedback = mapApiFailure(res)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!showPrepareCache && !showDeleteCache) Modifier.focusRequester(firstFocus) else Modifier)
            )

            feedback?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = NuvioTheme.extendedColors.textSecondary
                )
            }

            SettingsDialogActionRow {
                SettingsDialogActionButton(
                    text = "Fechar",
                    onClick = onDismiss
                )
            }
        }
    }
}
