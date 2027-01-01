package com.nuvio.tv.audiomux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionButton
import com.nuvio.tv.ui.screens.stream.streamLongPress
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance
import com.nuvio.tv.ui.v2.components.GlassRole
import com.nuvio.tv.ui.v2.components.ObsidianGlass
import com.nuvio.tv.ui.v2.components.arcControlLine
import com.nuvio.tv.ui.v2.components.arcSurfaceColor
import com.nuvio.tv.ui.v2.components.nuvioGlass
import com.nuvio.tv.ui.v2.components.nuvioRemoteClick
import com.nuvio.tv.ui.v2.components.nuvioV2Focus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AudioMuxStreamsViewModel @Inject constructor(
    val configStore: AudioMuxConfigStore,
    val sessionQueue: AudioMuxSessionQueue,
    private val healthMonitor: AudioMuxHealthMonitor
) : ViewModel() {

    val healthStatus: StateFlow<AudioMuxHealthStatus?> = healthMonitor.status

    val config = configStore.config

    init {
        AudioMuxPlaybackBridge.bindSessionQueue(sessionQueue)
    }

    fun refreshHealth(force: Boolean = false) {
        viewModelScope.launch {
            healthMonitor.refreshIfConfigured(force = force)
        }
    }

    fun prepareAndSelect(orderedStreams: List<Stream>, selected: Stream) {
        sessionQueue.setQueue(orderedStreams, selected)
    }

    fun visibleStreams(rawStreams: List<Stream>): List<AudioMuxClassifiedStream> {
        val visible = sessionQueue.filterVisible(rawStreams)
        return AudioMuxStreamClassifier.classifyAndSortFor1080pTv(visible)
    }
}

/**
 * Painel unificado de seleção de fontes do AudioMux TV integrado ao design system oficial
 * do Nuvio Arc (superfícies glass/arc, foco nativo do tema ativo, cabeçalhos discretos
 * por categoria e sem badges redundantes).
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AudioMuxStreamsPanel(
    rawStreams: List<Stream>,
    isLoading: Boolean,
    error: String?,
    onStreamSelected: (Stream) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    canonicalId: String? = null,
    contentType: String? = null,
    viewModel: AudioMuxStreamsViewModel = hiltViewModel()
) {
    val healthStatus by viewModel.healthStatus.collectAsState()
    val config by viewModel.config.collectAsState(initial = AudioMuxConfig())
    val colors = NuvioTheme.colors
    val extendedColors = NuvioTheme.extendedColors
    var contextItem by remember { mutableStateOf<AudioMuxClassifiedStream?>(null) }
    var hiddenVersion by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.refreshHealth(force = false)
    }

    val classified = remember(rawStreams, hiddenVersion) {
        viewModel.visibleStreams(rawStreams)
    }
    val orderedRaw = remember(classified) { classified.map { it.stream } }
    val grouped = remember(classified) {
        classified.groupBy { it.category }.toSortedMap(compareBy { it.order })
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Fontes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.TextPrimary
                )
                healthStatus?.let { AudioMuxStatusBadge(health = it) }
            }

            SettingsDialogActionButton(
                text = "Atualizar",
                onClick = {
                    viewModel.refreshHealth(force = true)
                    onRefresh()
                }
            )
        }

        Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = AudioMuxErrorTranslator.MSG_OPENING,
                        style = MaterialTheme.typography.bodyLarge,
                        color = extendedColors.textSecondary
                    )
                }
            }
            error != null -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (healthStatus?.online == false) {
                            AudioMuxErrorTranslator.MSG_SERVER_OFFLINE
                        } else {
                            "Não foi possível carregar as fontes."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))
                    SettingsDialogActionButton(
                        text = "Tentar novamente",
                        primary = true,
                        onClick = {
                            viewModel.refreshHealth(force = true)
                            onRetry()
                        }
                    )
                }
            }
            classified.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Nenhuma fonte encontrada para este título.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = extendedColors.textSecondary
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 24.dp)
                ) {
                    grouped.forEach { (category, itemsInCategory) ->
                        item(key = "header_${category.name}") {
                            Text(
                                text = category.labelPtBr,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = extendedColors.textTertiary,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                            )
                        }
                        itemsIndexed(
                            items = itemsInCategory,
                            key = { index, item ->
                                "${category.name}_${index}_${item.stream.url.orEmpty()}_${item.stream.name.orEmpty()}"
                            }
                        ) { _, item ->
                            AudioMuxStreamCard(
                                item = item,
                                onClick = {
                                    viewModel.prepareAndSelect(orderedRaw, item.stream)
                                    onStreamSelected(item.stream)
                                },
                                onLongPress = { contextItem = item }
                            )
                        }
                    }
                }
            }
        }
    }

    contextItem?.let { selected ->
        AudioMuxSourceContextDialog(
            item = selected,
            canonicalId = canonicalId,
            contentType = contentType,
            serverUrl = config.activeServerUrl,
            profileId = config.clientId.ifBlank { null },
            onDismiss = { contextItem = null },
            onBlockedOrHidden = { url ->
                viewModel.sessionQueue.hideForSession(url)
                AudioMuxPlaybackBridge.hideUrlForSession(url)
                hiddenVersion++
            },
            onCacheDeleted = onRefresh
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun AudioMuxStreamCard(
    item: AudioMuxClassifiedStream,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }

    AudioMuxStreamSurface(
        onClick = onClick,
        focused = focused,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .streamLongPress(onLongPress)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = item.stream.name?.replace('\n', ' ').orEmpty()
                    .ifBlank { item.category.labelPtBr },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = NuvioTheme.colors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val detail = item.stream.title ?: item.stream.description
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail.replace("\n", " • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = NuvioTheme.extendedColors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun AudioMuxStreamSurface(
    onClick: () -> Unit,
    focused: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    if (LocalV2Appearance.current != null) {
        val shape = remember { RoundedCornerShape(18.dp) }
        Box(
            modifier
                .nuvioV2Focus(focused, shape, stationary = true)
                .nuvioGlass(GlassRole.CONTROL, focused, shape, clipContent = false)
                .nuvioRemoteClick(onClick)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
        ) { content() }
    } else {
        val shape = RoundedCornerShape(NuvioTheme.radii.md)
        val body = arcSurfaceColor(NuvioTheme.colors.BackgroundElevated)
        val line = arcControlLine(Color.Transparent)
        val cutRing = ObsidianGlass.originalCutRing()
        Card(
            onClick = onClick,
            modifier = modifier.then(with(ObsidianGlass) { Modifier.originalCutRing(shape, { focused }, cutRing) }),
            colors = CardDefaults.colors(containerColor = body, focusedContainerColor = body),
            border = CardDefaults.border(
                border = Border(BorderStroke(NuvioTheme.spacing.hairline, line), shape = shape),
                focusedBorder = if (cutRing) {
                    Border(BorderStroke(NuvioTheme.spacing.hairline, line), shape = shape)
                } else {
                    Border(border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs), shape = shape)
                }
            ),
            shape = CardDefaults.shape(shape = shape),
            scale = CardDefaults.scale(focusedScale = 1f)
        ) { content() }
    }
}
