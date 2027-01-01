package com.nuvio.tv.audiomux

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance
import com.nuvio.tv.ui.v2.components.GlassRole
import com.nuvio.tv.ui.v2.components.SurfaceKind
import com.nuvio.tv.ui.v2.components.arcSurface
import com.nuvio.tv.ui.v2.components.nuvioGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Faz polling leve em `GET /proxy/hls/:token/status` enquanto o player está carregando
 * ou em rebuffer, mantendo `AudioMuxPlaybackBridge.statusMessage` sincronizado com a
 * etapa real do backend (ex: extraindo áudio, sincronizando, preparando legendas).
 */
@Composable
fun AudioMuxBackendStatusPoller(
    active: Boolean,
    streamUrl: String?
) {
    LaunchedEffect(active, streamUrl) {
        if (!active || streamUrl.isNullOrBlank()) return@LaunchedEffect
        while (isActive) {
            val keepPolling = AudioMuxPlaybackBridge.pollBackendStatusOnce()
            if (!keepPolling) break
            delay(1_200L)
        }
    }
}

/**
 * Indicador discreto exibido sobre o vídeo apenas durante rebuffer (quando o LoadingOverlay
 * já fechou), usando as superfícies oficiais glass/arc do Nuvio Arc.
 */
@Composable
fun AudioMuxBufferingStatusBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    val colors = NuvioTheme.colors
    val shape = RoundedCornerShape(999.dp)
    val v2 = LocalV2Appearance.current != null

    Row(
        modifier = modifier
            .then(
                if (v2) {
                    Modifier.nuvioGlass(GlassRole.HUD, shape = shape)
                } else {
                    Modifier
                        .arcSurface(SurfaceKind.PLAIN, shape, colors.PlayerOverlay.copy(alpha = 0.88f))
                        .border(NuvioTheme.spacing.hairline, colors.BorderMuted, shape)
                }
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(colors.Secondary)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = colors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
