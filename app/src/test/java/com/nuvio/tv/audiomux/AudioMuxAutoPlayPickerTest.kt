package com.nuvio.tv.audiomux

import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioMuxAutoPlayPickerTest {

    private fun stream(
        url: String,
        name: String,
        title: String? = null,
        bingeGroup: String? = null,
        quality: String? = null
    ): Stream = Stream(
        name = name,
        title = title,
        description = null,
        url = url,
        ytId = null,
        infoHash = null,
        fileIdx = null,
        externalUrl = null,
        behaviorHints = bingeGroup?.let {
            StreamBehaviorHints(
                notWebReady = null,
                bingeGroup = it,
                countryWhitelist = null,
                proxyHeaders = null
            )
        },
        addonName = "AudioMux",
        addonLogo = null,
        quality = quality
    )

    @Test
    fun `selectBestStream prioriza CACHE mesmo quando ha DIRECT_PTBR e REMUX`() {
        val remux = stream(
            url = "http://srv/proxy/hls/1/master.m3u8",
            name = "Remux 1080p",
            bingeGroup = "audiomux:remux"
        )
        val direct = stream(
            url = "http://srv/proxy/direct/2",
            name = "Direto PT-BR 1080p",
            bingeGroup = "audiomux:direct-ptbr"
        )
        val cached = stream(
            url = "http://srv/proxy/hls/3/master.m3u8",
            name = "Em Cache 1080p",
            bingeGroup = "audiomux:cache:abc"
        )

        val picked = AudioMuxAutoPlayPicker.selectBestStream(
            streams = listOf(remux, direct, cached),
            hiddenUrls = emptySet(),
            preferredBingeGroup = "audiomux:direct-ptbr"
        )
        assertEquals(cached.url, picked?.url)
    }

    @Test
    fun `selectBestStream prioriza 1080p sobre 2160p na mesma categoria`() {
        val uhd = stream(
            url = "http://srv/proxy/direct/4k",
            name = "Direto PT-BR 2160p",
            bingeGroup = "audiomux:direct-ptbr",
            quality = "2160p"
        )
        val fhd = stream(
            url = "http://srv/proxy/direct/1080",
            name = "Direto PT-BR 1080p",
            bingeGroup = "audiomux:direct-ptbr",
            quality = "1080p"
        )

        val picked = AudioMuxAutoPlayPicker.selectBestStream(
            streams = listOf(uhd, fhd),
            hiddenUrls = emptySet()
        )
        assertEquals(fhd.url, picked?.url)
    }

    @Test
    fun `selectBestStream respeita preferredBingeGroup dentro da mesma categoria e ignora URLs ocultas`() {
        val first = stream(
            url = "http://srv/proxy/hls/1/master.m3u8",
            name = "Remux 1080p A",
            bingeGroup = "audiomux:group-a"
        )
        val preferred = stream(
            url = "http://srv/proxy/hls/2/master.m3u8",
            name = "Remux 1080p B",
            bingeGroup = "audiomux:group-b"
        )

        assertEquals(
            preferred.url,
            AudioMuxAutoPlayPicker.selectBestStream(
                streams = listOf(first, preferred),
                hiddenUrls = emptySet(),
                preferredBingeGroup = "audiomux:group-b"
            )?.url
        )

        assertEquals(
            first.url,
            AudioMuxAutoPlayPicker.selectBestStream(
                streams = listOf(first, preferred),
                hiddenUrls = setOf(preferred.url!!),
                preferredBingeGroup = "audiomux:group-b"
            )?.url
        )
    }

    @Test
    fun `selectBestStream retorna null quando todas as fontes estao ocultas`() {
        val only = stream("http://srv/proxy/hls/1/master.m3u8", "Remux 1080p")
        assertNull(
            AudioMuxAutoPlayPicker.selectBestStream(
                streams = listOf(only),
                hiddenUrls = setOf(only.url!!)
            )
        )
    }
}
