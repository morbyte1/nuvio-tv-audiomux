package com.nuvio.tv.audiomux

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionButton
import com.nuvio.tv.ui.screens.settings.SettingsDialogActionRow
import com.nuvio.tv.ui.screens.settings.requestFocusAfterFrames

/**
 * Confirmação leve para o botão "Próxima fonte" na barra do player,
 * evitando troca acidental durante a reprodução.
 */
@Composable
fun AudioMuxNextSourceConfirmDialog(
    nextSourceLabel: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cancelFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        cancelFocus.requestFocusAfterFrames()
    }

    val subtitle = if (!nextSourceLabel.isNullOrBlank()) {
        "Próxima fonte: $nextSourceLabel\nO minuto atual será mantido."
    } else {
        "A reprodução passará para a próxima fonte disponível, mantendo o minuto atual."
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = "Trocar para a próxima fonte?",
        subtitle = subtitle,
        suppressFirstKeyUp = true
    ) {
        SettingsDialogActionRow {
            SettingsDialogActionButton(
                text = "Cancelar",
                onClick = onDismiss,
                modifier = Modifier.focusRequester(cancelFocus)
            )
            SettingsDialogActionButton(
                text = "Trocar fonte",
                primary = true,
                onClick = {
                    onDismiss()
                    onConfirm()
                }
            )
        }
    }
}
