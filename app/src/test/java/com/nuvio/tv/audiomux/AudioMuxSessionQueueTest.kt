package com.nuvio.tv.audiomux

import com.nuvio.tv.domain.model.Stream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioMuxSessionQueueTest {

    @After
    fun tearDown() {
        AudioMuxPlaybackBridge.clearHiddenInSession()
        AudioMuxPlaybackBridge.clear()
    }

    private fun fakeStream(url: String, name: String = "Stream"): Stream {
        return Stream(
            name = name,
            title = name,
            description = null,
            url = url,
            ytId = null,
            infoHash = null,
            fileIdx = null,
            externalUrl = null,
            behaviorHints = null,
            addonName = "AudioMux",
            addonLogo = null
        )
    }

    @Test
    fun `nextFailoverCandidate pula fonte atual, ocultas e falhas e respeita teto`() {
        val queue = AudioMuxSessionQueue()
        val s1 = fakeStream("http://srv/proxy/hls/1/master.m3u8", "S1")
        val s2 = fakeStream("http://srv/proxy/hls/2/master.m3u8", "S2")
        val s3 = fakeStream("http://srv/proxy/hls/3/master.m3u8", "S3")
        val s4 = fakeStream("http://srv/proxy/hls/4/master.m3u8", "S4")

        queue.setQueue(listOf(s1, s2, s3, s4), selected = s1)
        queue.hideForSession(s2.url)
        queue.markFailed(s1.url)

        val next1 = queue.nextFailoverCandidate(maxConsecutiveFailovers = 2)
        assertEquals(s3.url, next1?.url)

        val next2 = queue.nextFailoverCandidate(maxConsecutiveFailovers = 2)
        assertEquals(s4.url, next2?.url)

        val next3 = queue.nextFailoverCandidate(maxConsecutiveFailovers = 2)
        assertNull(next3)
    }

    @Test
    fun `nextFailoverCandidate ignora URL ocultada via AudioMuxPlaybackBridge`() {
        val queue = AudioMuxSessionQueue()
        val s1 = fakeStream("http://srv/proxy/hls/a/master.m3u8", "A")
        val s2 = fakeStream("http://srv/proxy/hls/b/master.m3u8", "B")
        val s3 = fakeStream("http://srv/proxy/hls/c/master.m3u8", "C")

        AudioMuxPlaybackBridge.noteStreamStarted(s2.url)
        AudioMuxPlaybackBridge.hideCurrentSourceForSession()

        queue.setQueue(listOf(s1, s2, s3), selected = s1)

        val candidate = queue.nextFailoverCandidate()
        assertEquals(s3.url, candidate?.url)
    }

    @Test
    fun `nextManualSource segue ordem exata da lista sem limite de 3 cliques e faz wrap`() {
        val queue = AudioMuxSessionQueue()
        val s1 = fakeStream("http://srv/proxy/hls/1/master.m3u8", "S1")
        val s2 = fakeStream("http://srv/proxy/hls/2/master.m3u8", "S2")
        val s3 = fakeStream("http://srv/proxy/hls/3/master.m3u8", "S3")
        val s4 = fakeStream("http://srv/proxy/hls/4/master.m3u8", "S4")
        val s5 = fakeStream("http://srv/proxy/hls/5/master.m3u8", "S5")

        queue.setQueue(listOf(s1, s2, s3, s4, s5), selected = s1)
        queue.hideForSession(s3.url)

        assertEquals(s2.url, queue.nextManualSource()?.url)
        assertEquals(s4.url, queue.nextManualSource()?.url) // pulou s3 oculta
        assertEquals(s5.url, queue.nextManualSource()?.url)
        assertEquals(s1.url, queue.nextManualSource()?.url) // wrap após último
        assertEquals(s2.url, queue.nextManualSource()?.url) // sem limite de 3 tentativas
    }

    @Test
    fun `nextManualSource usa fallback ordenado quando fila ainda esta vazia`() {
        val queue = AudioMuxSessionQueue()
        val s1 = fakeStream("http://srv/proxy/hls/1/master.m3u8", "S1")
        val s2 = fakeStream("http://srv/proxy/hls/2/master.m3u8", "S2")

        val next = queue.nextManualSource(fallbackOrderedStreams = listOf(s1, s2), currentUrl = s1.url)
        assertEquals(s2.url, next?.url)
    }
}
