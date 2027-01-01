package com.nuvio.tv.audiomux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.nuvio.tv.ui.v2.components.SurfaceKind
import com.nuvio.tv.ui.v2.components.arcControlLine
import com.nuvio.tv.ui.v2.components.arcSurface
import com.nuvio.tv.ui.v2.components.arcSurfaceColor
import com.nuvio.tv.ui.v2.components.nuvioGlass
import com.nuvio.tv.ui.v2.components.nuvioRemoteClick
import com.nuvio.tv.ui.v2.components.nuvioV2Focus

/**
 * Painel lateral limpo para troca rápida de fonte dentro do player no Modo Streaming AudioMux.
 * Sem abas multi-addon, respeitando fontes ocultadas na sessão e o Design System Nuvio Arc.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AudioMuxInPlayerSourcesPanel(
    rawStreams: List<Stream>,
    currentStreamUrl: String?,
    isLoading: Boolean,
    error: String?,
    focusRequester: FocusRequester,
    onClose: () -> Unit,
    onReload: () -> Unit,
    onStreamSelected: (Stream) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Fontes",
    subtitle: String = "Mantém o minuto atual",
    canonicalId: String? = null,
    contentType: String? = null,
    serverUrl: String = "",
    profileId: String? = null,
    onCacheDeleted: () -> Unit = {}
) {
    val colors = NuvioTheme.colors
    val extendedColors = NuvioTheme.extendedColors
    val v2 = LocalV2Appearance.current != null
    val panelShape = RoundedCornerShape(topStart = NuvioTheme.radii.xxl, bottomStart = NuvioTheme.radii.xxl)
    var contextItem by remember { mutableStateOf<AudioMuxClassifiedStream?>(null) }
    var hiddenVersion by remember { mutableStateOf(0) }

    val hiddenSnapshot = remember(hiddenVersion) { AudioMuxPlaybackBridge.hiddenSessionUrlsSnapshot() }
    val classified = remember(rawStreams, hiddenSnapshot) {
        val visible = rawStreams.filterNot { stream ->
            val url = stream.url?.trim().orEmpty()
            url.isNotBlank() && hiddenSnapshot.contains(url)
        }
        AudioMuxStreamClassifier.classifyAndSortFor1080pTv(visible)
    }
    val orderedRaw = remember(classified) { classified.map { it.stream } }
    val grouped = remember(classified) {
        classified.groupBy { it.category }.toSortedMap(compareBy { it.order })
    }

    LaunchedEffect(classified.isNotEmpty()) {
        if (classified.isNotEmpty()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(460.dp)
            .then(
                if (v2) {
                    Modifier.nuvioGlass(GlassRole.PANEL, shape = panelShape, stoneCard = true)
                } else {
                    Modifier
                        .arcSurface(SurfaceKind.PANEL, panelShape, colors.BackgroundCard)
                        .border(NuvioTheme.spacing.hairline, colors.BorderMuted, panelShape)
                }
            )
            .padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.textSecondary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsDialogActionButton(text = "Atualizar", onClick = onReload)
                SettingsDialogActionButton(text = "Fechar", onClick = onClose)
            }
        }

        Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))

        when {
            isLoading && classified.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Buscando fontes disponíveis...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extendedColors.textSecondary
                    )
                }
            }
            !error.isNullOrBlank() && classified.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = extendedColors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingsDialogActionButton(text = "Tentar novamente", primary = true, onClick = onReload)
                }
            }
            classified.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Nenhuma outra fonte disponível.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extendedColors.textSecondary
                    )
                }
            }
            else -> {
                var firstItemAssigned = false
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp)
                ) {
                    grouped.forEach { (category, itemsInCategory) ->
                        item(key = "inplayer_header_${category.name}") {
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
                                "inplayer_${category.name}_${index}_${item.stream.url.orEmpty()}"
                            }
                        ) { _, item ->
                            val isCurrent = !currentStreamUrl.isNullOrBlank() &&
                                item.stream.url?.trim() == currentStreamUrl.trim()
                            val itemModifier = if (!firstItemAssigned) {
                                firstItemAssigned = true
                                Modifier.focusRequester(focusRequester)
                            } else {
                                Modifier
                            }
                            AudioMuxInPlayerSourceRow(
                                item = item,
                                isCurrent = isCurrent,
                                onClick = {
                                    AudioMuxPlaybackBridge.setOrderedQueue(orderedRaw, item.stream)
                                    onStreamSelected(item.stream)
                                },
                                onLongPress = { contextItem = item },
                                modifier = itemModifier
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
            serverUrl = serverUrl.ifBlank { AudioMuxPlaybackBridge.activeOriginUrl().orEmpty() },
            profileId = profileId,
            onDismiss = { contextItem = null },
            onBlockedOrHidden = { url ->
                AudioMuxPlaybackBridge.hideUrlForSession(url)
                hiddenVersion++
            },
            onCacheDeleted = {
                onCacheDeleted()
                onReload()
            }
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun AudioMuxInPlayerSourceRow(
    item: AudioMuxClassifiedStream,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val colors = NuvioTheme.colors
    val extendedColors = NuvioTheme.extendedColors

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.stream.name?.replace('\n', ' ').orEmpty()
                        .ifBlank { item.category.labelPtBr },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isCurrent) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Em reprodução",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = colors.FocusRing
                    )
                }
            }
            val detail = item.stream.title ?: item.stream.description
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail.replace("\n", " • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (LocalV2Appearance.current != null) {
        val shape = remember { RoundedCornerShape(16.dp) }
        Box(
            modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .streamLongPress(onLongPress)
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
        val body = arcSurfaceColor(colors.BackgroundElevated)
        val line = arcControlLine(Color.Transparent)
        val cutRing = ObsidianGlass.originalCutRing()
        Card(
            onClick = onClick,
            modifier = modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .streamLongPress(onLongPress)
                .then(with(ObsidianGlass) { Modifier.originalCutRing(shape, { focused }, cutRing) }),
            colors = CardDefaults.colors(containerColor = body, focusedContainerColor = body),
            border = CardDefaults.border(
                border = Border(BorderStroke(NuvioTheme.spacing.hairline, line), shape = shape),
                focusedBorder = if (cutRing) {
                    Border(BorderStroke(NuvioTheme.spacing.hairline, line), shape = shape)
                } else {
                    Border(border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs), shape = shape)
                }
            ),
            shape = CardDefaults.shape(shape = shape)
        ) { content() }
    }
}
