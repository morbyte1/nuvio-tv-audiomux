package com.nuvio.tv.audiomux

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AudioMuxPlayerIconsTest {

    @Test
    fun `icones de Proxima fonte e Auto-Sync sao distintos entre si e nao colidem com a barra do player`() {
        val reservedBarIcons = setOf(
            Icons.Default.SkipNext,   // NEXT_EPISODE
            Icons.Default.Sync,       // parecido com RestartAlt / Refresh
            Icons.Default.RestartAlt, // RESTART
            Icons.Default.SwapHoriz,  // ENGINE
            Icons.Default.Equalizer,  // STATS
            Icons.Default.Speaker,    // AUDIO
            Icons.Default.Cloud       // SOURCES
        )

        assertEquals(Icons.Default.AltRoute, AudioMuxPlayerIcons.NextSource)
        assertEquals(Icons.Default.AutoFixHigh, AudioMuxPlayerIcons.AutoSync)
        assertNotEquals(AudioMuxPlayerIcons.NextSource, AudioMuxPlayerIcons.AutoSync)
        assertFalse(
            "NextSource não pode colidir com ícones já usados na barra",
            AudioMuxPlayerIcons.NextSource in reservedBarIcons
        )
        assertFalse(
            "AutoSync não pode colidir com ícones já usados na barra",
            AudioMuxPlayerIcons.AutoSync in reservedBarIcons
        )
    }
}
