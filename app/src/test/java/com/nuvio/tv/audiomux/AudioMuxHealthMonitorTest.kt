package com.nuvio.tv.audiomux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AudioMuxHealthMonitorTest {

    @Before
    fun setUp() {
        AudioMuxHealthMonitor.resetForTest()
    }

    @Test
    fun `markObservedOnlineShared substitui estado offline falso por online`() {
        AudioMuxHealthMonitor.publish(
            AudioMuxHealthStatus(online = false, checkedUrl = "http://192.168.1.50:7000", errorMessage = "offline")
        )
        assertFalse(AudioMuxHealthMonitor.currentSharedStatus()?.online == true)

        AudioMuxHealthMonitor.markObservedOnlineShared("http://192.168.1.50:7000/")
        val updated = AudioMuxHealthMonitor.currentSharedStatus()
        assertEquals(true, updated?.online)
        assertEquals("http://192.168.1.50:7000", updated?.checkedUrl)
    }

    @Test
    fun `shouldDisplayStatusBadge exibe apenas quando offline no modo padrao`() {
        val online = AudioMuxHealthStatus(online = true, ok = true, ffmpegAvailable = true, ffprobeAvailable = true)
        val offline = AudioMuxHealthStatus(online = false)

        assertFalse(AudioMuxHealthMonitor.shouldDisplayStatusBadge(null, showOnlyWhenOffline = true))
        assertFalse(AudioMuxHealthMonitor.shouldDisplayStatusBadge(online, showOnlyWhenOffline = true))
        assertTrue(AudioMuxHealthMonitor.shouldDisplayStatusBadge(offline, showOnlyWhenOffline = true))

        assertTrue(AudioMuxHealthMonitor.shouldDisplayStatusBadge(online, showOnlyWhenOffline = false))
        assertTrue(AudioMuxHealthMonitor.shouldDisplayStatusBadge(offline, showOnlyWhenOffline = false))
    }
}
