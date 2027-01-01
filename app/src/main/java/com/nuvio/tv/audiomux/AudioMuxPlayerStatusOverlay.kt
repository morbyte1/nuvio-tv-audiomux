package com.nuvio.tv.audiomux

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.accentBrush
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance
import com.nuvio.tv.ui.v2.components.GlassRole
import com.nuvio.tv.ui.v2.components.SurfaceKind
import com.nuvio.tv.ui.v2.components.arcSurface
import com.nuvio.tv.ui.v2.components.nuvioGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Faz polling leve em `GET /proxy/hls/:token/status` ou `/proxy/smart/:token/status`
 * enquanto o player está carregando ou em rebuffer, mantendo a mensagem real do backend.
 */
@Composable
fun AudioMuxBackendStatusPoller(
    active: Boolean,
    streamUrl: String?
) {
    LaunchedEffect(active, streamUrl) {
        if (!active || streamUrl.isNullOrBlank()) return@LaunchedEffect
        while (isActive) {
            val keepPolling = AudioMuxPlaybackBridge.pollBackendStatusOnce(streamUrl)
            if (!keepPolling) break
            delay(1_200L)
        }
    }
}

/**
 * Throbber pequeno e simples para acompanhar a mensagem única de carregamento acima do texto.
 */
@Composable
fun AudioMuxCompactThrobber(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    strokeWidth: Dp = 2.dp
) {
    val brush = NuvioTheme.palette.accentBrush()
    val trackColor = NuvioTheme.colors.TextPrimary.copy(alpha = 0.16f)
    val transition = rememberInfiniteTransition(label = "audioMuxThrobber")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "audioMuxThrobberRotation"
    )
    Canvas(modifier = modifier.size(size)) {
        val strokePx = strokeWidth.toPx()
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = stroke
        )
        drawArc(
            brush = brush,
            startAngle = rotation,
            sweepAngle = 100f,
            useCenter = false,
            style = stroke
        )
    }
}

/**
 * Notificação discreta no topo central do player (rebuffer ou início/fim do Auto-Sync).
 */
@Composable
fun AudioMuxTopHudNoticePill(
    notice: AudioMuxPlaybackBridge.HudNotice?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = notice != null,
        enter = fadeIn(animationSpec = tween(180)),
        exit = fadeOut(animationSpec = tween(220)),
        modifier = modifier
    ) {
        notice?.let { current ->
            AudioMuxBufferingStatusBanner(
                message = current.message,
                showSpinner = current.inProgress
            )
        }
    }
}

/**
 * Indicador discreto exibido sobre o vídeo apenas durante rebuffer ou avisos rápidos,
 * usando as superfícies oficiais glass/arc do Nuvio Arc.
 */
@Composable
fun AudioMuxBufferingStatusBanner(
    message: String,
    modifier: Modifier = Modifier,
    showSpinner: Boolean = false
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
        if (showSpinner) {
            AudioMuxCompactThrobber(size = 14.dp, strokeWidth = 1.8.dp)
        } else {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.Secondary)
            )
        }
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
