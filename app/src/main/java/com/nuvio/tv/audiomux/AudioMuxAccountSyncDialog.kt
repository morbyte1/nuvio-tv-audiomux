package com.nuvio.tv.audiomux

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionButton
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionRow
import com.nuvio.tv.ui.screens.settings.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Diálogo nativo de sincronização AudioMux (TV <-> Celular via `<serverUrl>/conta`),
 * dispensando SimKL, MDBList ou Trakt. Segue o padrão visual `NuvioDialog` / `WebLinkDialog`.
 */
@Composable
fun AudioMuxAccountSyncDialog(
    serverUrl: String,
    onDismiss: () -> Unit,
    onSyncNow: (suspend () -> String)? = null
) {
    val contaUrl = remember(serverUrl) { AudioMuxAccountSyncClient.buildContaUrl(serverUrl) }
    val qrBitmap by produceState<ImageBitmap?>(null, contaUrl) {
        if (contaUrl.isBlank()) return@produceState
        value = withContext(Dispatchers.Default) {
            runCatching { QrCodeGenerator.generate(contaUrl, size = 360, margin = 1).asImageBitmap() }.getOrNull()
        }
    }
    val scope = rememberCoroutineScope()
    val closeFocus = remember { FocusRequester() }
    var statusText by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        closeFocus.requestFocusAfterFrames()
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = "Sincronização AudioMux",
        subtitle = "Escaneie no celular para gerenciar perfis, PIN, biblioteca e continuar assistindo no próprio servidor."
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (contaUrl.isNotBlank()) {
                Box(
                    modifier = Modifier.size(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    qrBitmap?.let { bitmap ->
                        Image(
                            bitmap = bitmap,
                            contentDescription = "QR Code para conta e sincronização",
                            modifier = Modifier
                                .background(Color.White, RoundedCornerShape(NuvioTheme.radii.sm))
                                .padding(6.dp)
                                .size(168.dp)
                        )
                    }
                }
                Text(
                    text = contaUrl,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    color = NuvioTheme.colors.TextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = "Configure primeiro o endereço do servidor em Servidor AudioMux.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.extendedColors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }

            statusText?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = NuvioTheme.extendedColors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }

            SettingsDialogActionRow {
                if (onSyncNow != null && contaUrl.isNotBlank()) {
                    SettingsDialogActionButton(
                        text = if (syncing) "Sincronizando..." else "Sincronizar agora",
                        primary = true,
                        enabled = !syncing,
                        onClick = {
                            scope.launch {
                                syncing = true
                                statusText = "Sincronizando com o servidor..."
                                statusText = runCatching { onSyncNow() }
                                    .getOrElse { "Não foi possível sincronizar agora." }
                                syncing = false
                            }
                        }
                    )
                }
                SettingsDialogActionButton(
                    text = "Fechar",
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(closeFocus)
                )
            }
        }
    }
}
