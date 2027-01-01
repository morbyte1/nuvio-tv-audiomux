package com.nuvio.tv.audiomux

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionButton
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionRow
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dialog com QR Code local apontando para `<serverUrl>/sync`, permitindo ajustar
 * offset e disparar Auto-Sync pelo celular sem digitar nada nem guardar PIN na TV.
 */
@Composable
fun AudioMuxSyncQrDialog(
    syncUrl: String,
    onDismiss: () -> Unit,
    onSkipAndHideSource: (() -> Unit)? = null
) {
    val qrBitmap by produceState<ImageBitmap?>(null, syncUrl) {
        value = withContext(Dispatchers.Default) {
            runCatching { QrCodeGenerator.generate(syncUrl, size = 360, margin = 2).asImageBitmap() }.getOrNull()
        }
    }
    var health by remember { mutableStateOf<AudioMuxHealthStatus?>(null) }
    val scope = rememberCoroutineScope()
    val closeFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        closeFocus.requestFocusAfterFrames()
        health = AudioMuxPlaybackBridge.fetchHealthForActiveServer()
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = "Ajustar áudio (QR)",
        subtitle = "Escaneie no celular para abrir a tela de sincronia do servidor — sem PIN salvo na TV."
    ) {
        Box(
            modifier = Modifier
                .size(196.dp)
                .align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center
        ) {
            qrBitmap?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = "QR Code para sincronia de áudio AudioMux",
                    modifier = Modifier
                        .background(Color.White, RoundedCornerShape(NuvioTheme.radii.sm))
                        .padding(8.dp)
                        .size(180.dp)
                )
            }
        }

        Text(
            text = syncUrl,
            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
            color = NuvioTheme.colors.TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        health?.let { status ->
            Spacer(modifier = Modifier.height(6.dp))
            AudioMuxHealthDiagnosticsCard(
                health = status,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SettingsDialogActionRow {
            if (onSkipAndHideSource != null) {
                SettingsDialogActionButton(
                    text = "Pular e ocultar fonte",
                    onClick = {
                        AudioMuxPlaybackBridge.hideCurrentSourceForSession()
                        onDismiss()
                        onSkipAndHideSource()
                    }
                )
            }
            SettingsDialogActionButton(
                text = "Atualizar status",
                onClick = {
                    scope.launch {
                        health = AudioMuxPlaybackBridge.fetchHealthForActiveServer()
                    }
                }
            )
            SettingsDialogActionButton(
                text = "Fechar",
                onClick = onDismiss,
                modifier = Modifier.focusRequester(closeFocus)
            )
        }
    }
}

/**
 * Cartão compacto de diagnóstico de `GET /health` exibido na tela de configuração
 * e no dialog rápido do player.
 */
@Composable
fun AudioMuxHealthDiagnosticsCard(
    health: AudioMuxHealthStatus,
    modifier: Modifier = Modifier
) {
    val colors = NuvioTheme.colors
    Column(
        modifier = modifier
            .background(
                color = colors.Background.copy(alpha = 0.6f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Diagnóstico do servidor",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.TextPrimary
            )
            AudioMuxStatusBadge(health = health)
        }

        if (!health.online) {
            Text(
                text = health.errorMessage ?: "Servidor AudioMux offline na rede.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.Error
            )
        } else {
            val ffmpegText = if (health.ffmpegAvailable && health.ffprobeAvailable) "OK" else "Indisponível"
            val diskFreeGb = health.diskFreeMb / 1024.0
            val uptimeMin = health.uptimeSeconds / 60L
            Text(
                text = "FFmpeg/FFprobe: $ffmpegText • Jobs ativos: ${health.activeHlsJobs} • Caches: ${health.completedCaches}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.TextSecondary
            )
            Text(
                text = "Disco livre: %.1f GB • Uptime: ${uptimeMin} min".format(diskFreeGb),
                style = MaterialTheme.typography.bodySmall,
                color = colors.TextSecondary
            )
        }
    }
}
