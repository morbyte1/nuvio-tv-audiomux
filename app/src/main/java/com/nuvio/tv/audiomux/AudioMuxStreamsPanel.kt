package com.nuvio.tv.audiomux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.ui.theme.NuvioTheme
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
    private val healthClient: AudioMuxHealthClient
) : ViewModel() {

    private val _healthStatus = MutableStateFlow<AudioMuxHealthStatus?>(null)
    val healthStatus: StateFlow<AudioMuxHealthStatus?> = _healthStatus.asStateFlow()

    val config = configStore.config

    fun refreshHealth() {
        viewModelScope.launch {
            val activeUrl = configStore.current().activeServerUrl
            if (activeUrl.isNotBlank()) {
                _healthStatus.value = healthClient.check(activeUrl)
            }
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
 * Painel unificado de seleção de fontes do AudioMux TV (sem abas multi-addon).
 * Agrupa por: Em Cache -> Direto PT-BR -> Remux -> Fallback BR -> Original + Legenda
 * e destaca opções 1080p recomendadas para a TCL 43S5K.
 */
@Composable
fun AudioMuxStreamsPanel(
    rawStreams: List<Stream>,
    isLoading: Boolean,
    error: String?,
    onStreamSelected: (Stream) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AudioMuxStreamsViewModel = hiltViewModel()
) {
    val healthStatus by viewModel.healthStatus.collectAsState()
    val colors = NuvioTheme.colors

    LaunchedEffect(Unit) {
        viewModel.refreshHealth()
    }

    val classified = remember(rawStreams) {
        viewModel.visibleStreams(rawStreams)
    }
    val orderedRaw = remember(classified) { classified.map { it.stream } }
    val grouped = remember(classified) {
        classified.groupBy { it.category }.toSortedMap(compareBy { it.order })
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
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
                    text = "Fontes AudioMux",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.TextPrimary
                )
                healthStatus?.let { AudioMuxStatusBadge(health = it) }
            }

            OutlinedButton(
                onClick = {
                    viewModel.refreshHealth()
                    onRefresh()
                }
            ) {
                Text("Atualizar", color = colors.TextPrimary)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = AudioMuxErrorTranslator.MSG_OPENING,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.TextSecondary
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
                            "Não foi possível carregar as fontes do AudioMux."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            viewModel.refreshHealth()
                            onRetry()
                        }
                    ) {
                        Text("Tentar novamente", color = colors.TextPrimary)
                    }
                }
            }
            classified.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Nenhuma fonte encontrada para este título.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.TextSecondary
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    grouped.forEach { (category, itemsInCategory) ->
                        item(key = "header_${category.name}") {
                            Text(
                                text = category.labelPtBr,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.Success,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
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
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioMuxStreamCard(
    item: AudioMuxClassifiedStream,
    onClick: () -> Unit
) {
    val colors = NuvioTheme.colors
    var focused by remember { mutableStateOf(false) }

    val borderColor = when {
        focused -> colors.Success
        item.isRecommendedFor1080pTv -> colors.Success.copy(alpha = 0.45f)
        else -> colors.TextSecondary.copy(alpha = 0.22f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (focused) colors.Success.copy(alpha = 0.14f) else colors.BackgroundCard,
        border = BorderStroke(if (focused) 2.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = item.stream.name?.replace('\n', ' ').orEmpty()
                        .ifBlank { item.category.labelPtBr },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (item.resolutionHeight == 1080) {
                    SmallTagBadge(
                        text = "1080p • Recomendado",
                        background = colors.Success.copy(alpha = 0.2f),
                        textColor = colors.Success
                    )
                } else if (item.resolutionHeight == 2160) {
                    SmallTagBadge(
                        text = "4K pesado",
                        background = Color(0xFFFFB74D).copy(alpha = 0.2f),
                        textColor = Color(0xFFFFB74D)
                    )
                }

                SmallTagBadge(
                    text = item.category.shortBadgePtBr,
                    background = colors.TextSecondary.copy(alpha = 0.16f),
                    textColor = colors.TextSecondary
                )
            }

            val detail = item.stream.title ?: item.stream.description
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail.replace("\n", " • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SmallTagBadge(
    text: String,
    background: Color,
    textColor: Color
) {
    Box(
        modifier = Modifier
            .background(background, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}
