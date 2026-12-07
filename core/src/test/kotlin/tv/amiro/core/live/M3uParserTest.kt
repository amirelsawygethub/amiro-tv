package tv.amiro.core.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uParserTest {
    private fun resource(name: String) = javaClass.getResourceAsStream("/live/$name")!!.bufferedReader()

    @Test fun freeTv_readsAttributesHeaderAndMarkers() {
        val p = resource("freetv-sample.m3u8").useLines { M3uParser.parse(it) }
        assertEquals(listOf("https://epg.example/a.xml.gz", "https://epg.example/b.xml.gz"), p.epgUrls)
        assertEquals(listOf("Kanali 7", "Aghapy TV", "Rai 1", "Old Http"), p.channels.map { it.name })
        val aghapy = p.channels[1]
        assertEquals("Egypt", aghapy.group)
        assertEquals("AghapyTV.eg", aghapy.tvgId)
        assertEquals("https://upload.wikimedia.org/AghapyTV.jpg", aghapy.logoUrl)
        assertEquals("https://5b622f07944df.streamlock.net/aghapy.tv/aghapy.smil/playlist.m3u8", aghapy.url)
        assertTrue(p.channels[2].geoBlocked)
        assertFalse(aghapy.geoBlocked)
        assertEquals(2, p.skipped) // Twitch and YouTube entries cannot play in the native player.
    }

    @Test fun httpStreams_droppedWhenNotAllowed() {
        val p = resource("freetv-sample.m3u8").useLines { M3uParser.parse(it, allowHttp = false) }
        assertFalse(p.channels.any { it.url.startsWith("http://") })
        assertEquals(3, p.skipped)
    }

    @Test fun iptvOrg_crlfCommaInNameVlcOptionsAndExtgrp() {
        val p = resource("iptvorg-sample.m3u").useLines { M3uParser.parse(it) }
        assertEquals(listOf("Aghapy TV", "Rotana, Cinema", "No Attributes"), p.channels.map { it.name })
        val rotana = p.channels[1]
        assertEquals("https://rotana.net/", rotana.referrer)
        assertEquals("Mozilla/5.0 (X11; Linux)", rotana.userAgent)
        assertNull(rotana.logoUrl)
        assertTrue(rotana.geoBlocked)
        assertEquals("Misc", p.channels[2].group)
        assertEquals("https://plain.example/stream.ts", p.channels[2].url)
        assertTrue(p.epgUrls.isEmpty())
    }

    @Test fun optionsDoNotLeakToNextChannel() {
        val text = """
            #EXTM3U
            #EXTINF:-1,A
            #EXTVLCOPT:http-user-agent=UA
            https://a.example/a.m3u8
            #EXTINF:-1,B
            https://b.example/b.m3u8
        """.trimIndent()
        val p = M3uParser.parse(text)
        assertEquals("UA", p.channels[0].userAgent)
        assertNull(p.channels[1].userAgent)
    }

    @Test fun bareUrlsWithoutExtinf_areKept() {
        val p = M3uParser.parse("#EXTM3U\nhttps://x.example/live.m3u8\n\n")
        assertEquals(1, p.channels.size)
        assertEquals("https://x.example/live.m3u8", p.channels[0].url)
    }

    @Test fun garbageInput_givesEmptyPlaylist() {
        val p = M3uParser.parse("<html><body>Not found</body></html>")
        assertTrue(p.channels.isEmpty())
    }

    @Test fun maxChannels_caps() {
        val text = (1..50).joinToString("\n") { "#EXTINF:-1,C$it\nhttps://c.example/$it.m3u8" }
        assertEquals(10, M3uParser.parse(text.lineSequence(), maxChannels = 10).channels.size)
    }

    @Test fun largePlaylist_parsesQuickly() {
        val text = (1..12_000).joinToString("\n") {
            "#EXTINF:-1 tvg-id=\"C$it.eg\" tvg-logo=\"https://logo.example/$it.png\" group-title=\"News;General\",Channel $it (1080p)\nhttps://c.example/$it/index.m3u8"
        }
        M3uParser.parse(text) // Warm up.
        val start = System.nanoTime()
        val p = M3uParser.parse(text)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertEquals(12_000, p.channels.size)
        assertTrue("took $ms ms", ms < 2_000)
    }

    @Test fun cleanName_stripsTagsAndResolution() {
        assertEquals("Al Ghad TV", M3uParser.cleanName("Al Ghad TV (1080p) [Not 24/7]"))
        assertEquals("Kanali 7", M3uParser.cleanName("Kanali 7 Ⓢ"))
    }

    @Test fun zap_wrapsBothWays() {
        assertEquals(1, zap(0, 5, 1))
        assertEquals(0, zap(4, 5, 1))
        assertEquals(4, zap(0, 5, -1))
        assertEquals(0, zap(3, 0, 1))
    }
}
