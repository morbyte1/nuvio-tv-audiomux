package com.nuvio.tv.audiomux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionButton
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance
import com.nuvio.tv.ui.v2.components.GlassRole
import com.nuvio.tv.ui.v2.components.SurfaceKind
import com.nuvio.tv.ui.v2.components.arcSurface
import com.nuvio.tv.ui.v2.components.arcSurfaceColor
import com.nuvio.tv.ui.v2.components.nuvioGlass

/**
 * Tela única de configuração do servidor AudioMux (reutilizada no onboarding e em Configurações),
 * harmonizada com o visual oficial do Nuvio Arc.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AudioMuxSetupScreen(
    isOnboarding: Boolean = false,
    onCompleted: () -> Unit = {},
    onSkip: (() -> Unit)? = null,
    onBackPress: () -> Unit = onCompleted,
    viewModel: AudioMuxSetupViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val colors = NuvioTheme.colors
    val extendedColors = NuvioTheme.extendedColors
    val v2 = LocalV2Appearance.current != null
    val panelShape = RoundedCornerShape(NuvioTheme.radii.xxl)

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.TextPrimary,
        unfocusedTextColor = colors.TextPrimary,
        focusedContainerColor = arcSurfaceColor(colors.BackgroundElevated).copy(alpha = 0.7f),
        unfocusedContainerColor = arcSurfaceColor(colors.BackgroundElevated).copy(alpha = 0.45f),
        focusedBorderColor = colors.FocusRing,
        unfocusedBorderColor = colors.BorderMuted,
        focusedLabelColor = colors.TextPrimary,
        unfocusedLabelColor = extendedColors.textSecondary,
        focusedPlaceholderColor = extendedColors.textTertiary,
        unfocusedPlaceholderColor = extendedColors.textTertiary,
        cursorColor = colors.FocusRing
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.Background)
            .padding(horizontal = 40.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .then(
                    if (v2) {
                        Modifier.nuvioGlass(GlassRole.PANEL, shape = panelShape, stoneCard = true)
                    } else {
                        Modifier
                            .arcSurface(SurfaceKind.PANEL, panelShape, colors.BackgroundCard)
                            .border(NuvioTheme.spacing.hairline, colors.BorderMuted, panelShape)
                    }
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isOnboarding) "Conectar ao AudioMux" else "Servidor AudioMux",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Informe o endereço do seu servidor nuvio-audiomux na rede local ou via Tailscale.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extendedColors.textSecondary
                    )
                }

                state.healthStatus?.let { health ->
                    AudioMuxStatusBadge(health = health)
                }
            }

            OutlinedTextField(
                value = state.serverUrl,
                onValueChange = viewModel::onServerUrlChanged,
                label = { Text("Endereço do servidor (LAN ou Tailscale)") },
                placeholder = { Text("http://192.168.1.50:7000") },
                singleLine = true,
                shape = RoundedCornerShape(NuvioTheme.radii.md),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next
                ),
                colors = textFieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = state.fallbackUrl,
                onValueChange = viewModel::onFallbackUrlChanged,
                label = { Text("Endereço alternativo opcional (LAN ↔ Tailscale)") },
                placeholder = { Text("https://seu-servidor.ts.net") },
                singleLine = true,
                shape = RoundedCornerShape(NuvioTheme.radii.md),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next
                ),
                colors = textFieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = state.clientId,
                onValueChange = viewModel::onClientIdChanged,
                label = { Text("clientId opcional (Modo 2 Pessoas)") },
                placeholder = { Text("tv-sala") },
                singleLine = true,
                shape = RoundedCornerShape(NuvioTheme.radii.md),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done
                ),
                colors = textFieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            val previewUrl = AudioMuxConfig(
                serverUrl = state.serverUrl,
                fallbackUrl = state.fallbackUrl,
                clientId = state.clientId,
                useFallbackAsActive = state.useFallbackAsActive
            ).manifestUrl()
            if (previewUrl.isNotBlank()) {
                Text(
                    text = "Manifesto ativo: $previewUrl",
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.textTertiary
                )
            }

            state.healthStatus?.let { health ->
                AudioMuxHealthDiagnosticsCard(
                    health = health,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            state.feedbackMessage?.let { message ->
                val feedbackShape = RoundedCornerShape(NuvioTheme.radii.sm)
                val accent = if (state.feedbackIsError) colors.Error else colors.Secondary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accent.copy(alpha = 0.12f), feedbackShape)
                        .border(BorderStroke(1.dp, accent.copy(alpha = 0.35f)), feedbackShape)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.TextPrimary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsDialogActionButton(
                    text = if (state.isSaving) "Conectando..." else "Salvar e conectar",
                    primary = true,
                    enabled = !state.isSaving && !state.isTesting,
                    onClick = { viewModel.saveAndConnect(onConnected = onCompleted) }
                )

                SettingsDialogActionButton(
                    text = if (state.isTesting) "Testando..." else "Testar conexão",
                    enabled = !state.isTesting && !state.isSaving,
                    onClick = viewModel::testConnection
                )

                if (state.fallbackUrl.isNotBlank()) {
                    SettingsDialogActionButton(
                        text = if (state.useFallbackAsActive) "Usar primária" else "Usar alternativa",
                        enabled = !state.isTesting && !state.isSaving,
                        onClick = viewModel::toggleActiveEndpoint
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (isOnboarding && onSkip != null) {
                    SettingsDialogActionButton(
                        text = "Pular",
                        onClick = onSkip
                    )
                } else if (!isOnboarding) {
                    SettingsDialogActionButton(
                        text = "Voltar",
                        onClick = onBackPress
                    )
                }
            }
        }
    }
}

/**
 * Indicador sutil de disponibilidade do servidor AudioMux, alinhado à paleta neutra do Nuvio Arc.
 */
@Composable
fun AudioMuxStatusBadge(
    health: AudioMuxHealthStatus,
    modifier: Modifier = Modifier
) {
    val colors = NuvioTheme.colors
    val extendedColors = NuvioTheme.extendedColors
    val dotColor = when {
        !health.online -> colors.Error
        health.isDegraded -> colors.Warning
        health.activeHlsJobs > 0 -> colors.Info
        else -> colors.Success.copy(alpha = 0.85f)
    }
    val label = when {
        !health.online -> "Offline"
        health.isDegraded -> "Degradado"
        health.activeHlsJobs > 0 -> "Ativo (${health.activeHlsJobs})"
        else -> "Online"
    }

    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .background(arcSurfaceColor(colors.BackgroundElevated).copy(alpha = 0.7f), shape)
            .border(NuvioTheme.spacing.hairline, colors.BorderMuted, shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = extendedColors.textSecondary,
            fontWeight = FontWeight.Medium
        )
    }
}
