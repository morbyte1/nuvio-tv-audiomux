package com.nuvio.tv.audiomux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nuvio.tv.ui.theme.NuvioTheme

/**
 * Tela única de configuração do servidor AudioMux (reutilizada no onboarding e em Configurações).
 * Não exibe UI de múltiplos addons.
 */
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

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.TextPrimary,
        unfocusedTextColor = colors.TextPrimary,
        focusedBorderColor = colors.Success,
        unfocusedBorderColor = colors.TextSecondary.copy(alpha = 0.45f),
        focusedLabelColor = colors.Success,
        unfocusedLabelColor = colors.TextSecondary,
        cursorColor = colors.Success
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.Background)
            .padding(horizontal = 40.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp),
            shape = RoundedCornerShape(18.dp),
            color = colors.BackgroundCard,
            border = BorderStroke(1.dp, colors.TextSecondary.copy(alpha = 0.2f))
        ) {
            Column(
                modifier = Modifier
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
                            text = if (isOnboarding) "Bem-vindo ao AudioMux TV" else "Servidor AudioMux",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Conecte diretamente ao seu servidor nuvio-audiomux (LAN ou Tailscale). Nenhum outro addon é necessário.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.TextSecondary
                        )
                    }

                    state.healthStatus?.let { health ->
                        AudioMuxStatusBadge(health = health)
                    }
                }

                OutlinedTextField(
                    value = state.serverUrl,
                    onValueChange = viewModel::onServerUrlChanged,
                    label = { Text("URL do servidor (LAN ou Tailscale)") },
                    placeholder = { Text("http://192.168.1.50:7000") },
                    singleLine = true,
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
                    label = { Text("URL alternativa opcional (LAN ↔ Tailscale)") },
                    placeholder = { Text("https://seu-servidor.ts.net") },
                    singleLine = true,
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
                        color = colors.TextSecondary
                    )
                }

                state.healthStatus?.let { health ->
                    AudioMuxHealthDiagnosticsCard(
                        health = health,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                state.feedbackMessage?.let { message ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (state.feedbackIsError) {
                            colors.Error.copy(alpha = 0.16f)
                        } else {
                            colors.Success.copy(alpha = 0.16f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (state.feedbackIsError) colors.Error.copy(alpha = 0.5f) else colors.Success.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { viewModel.saveAndConnect(onConnected = onCompleted) },
                        enabled = !state.isSaving && !state.isTesting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.Success,
                            contentColor = Color.Black
                        )
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.Black
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Salvar e conectar", fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = viewModel::testConnection,
                        enabled = !state.isTesting && !state.isSaving
                    ) {
                        if (state.isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.TextPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Testar conexão", color = colors.TextPrimary)
                    }

                    if (state.fallbackUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = viewModel::toggleActiveEndpoint,
                            enabled = !state.isTesting && !state.isSaving
                        ) {
                            Text(
                                text = if (state.useFallbackAsActive) "Usar primária" else "Usar alternativa",
                                color = colors.TextPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (isOnboarding && onSkip != null) {
                        OutlinedButton(onClick = onSkip) {
                            Text("Pular", color = colors.TextSecondary)
                        }
                    } else if (!isOnboarding) {
                        OutlinedButton(onClick = onBackPress) {
                            Text("Voltar", color = colors.TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AudioMuxStatusBadge(
    health: AudioMuxHealthStatus,
    modifier: Modifier = Modifier
) {
    val colors = NuvioTheme.colors
    val dotColor = when {
        !health.online -> colors.Error
        health.isDegraded -> Color(0xFFFFB74D)
        health.activeHlsJobs > 0 -> Color(0xFF64B5F6)
        else -> colors.Success
    }
    val label = when {
        !health.online -> "Offline"
        health.isDegraded -> "Degradado"
        health.activeHlsJobs > 0 -> "Ocupado (${health.activeHlsJobs})"
        else -> "Online"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = dotColor.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
