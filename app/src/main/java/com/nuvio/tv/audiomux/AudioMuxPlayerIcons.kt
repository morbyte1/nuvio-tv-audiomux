package com.nuvio.tv.audiomux

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Ícones exclusivos dos controles do AudioMux na barra do player,
 * evitando colisão visual com botões existentes do Nuvio Arc.
 */
object AudioMuxPlayerIcons {
    val NextSource: ImageVector
        get() = Icons.Default.AltRoute

    val AutoSync: ImageVector
        get() = Icons.Default.AutoFixHigh
}
