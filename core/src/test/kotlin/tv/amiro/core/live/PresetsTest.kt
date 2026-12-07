package tv.amiro.core.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.amiro.core.model.AppState
import tv.amiro.core.model.LiveSettings
import tv.amiro.core.store.StateStore
import java.io.File
import java.nio.file.Files

class PresetsTest {
    private val freeTv = LivePresets.byId("freetv")!!
    private val channels = listOf(
        Channel("A", "https://a/1.m3u8", group = "Egypt"),
        Channel("B", "https://a/2.m3u8", group = "Italy"),
        Channel("C", "https://a/3.m3u8", group = null),
    )

    @Test fun defaults_matchPresetFlags() {
        assertEquals(LivePresets.defaultEnabled, LiveSettings().enabledPlaylists)
        assertEquals(listOf("freetv", "iptv-eg"), LivePresets.defaultEnabled)
    }

    @Test fun presets_areOnlyTheGuideLists_httpsAndUnique() {
        assertEquals(LivePresets.all.size, LivePresets.all.map { it.id }.toSet().size)
        assertTrue(LivePresets.all.all { it.url.startsWith("https://") })
        assertFalse(LivePresets.all.any { "languages/ara" in it.url }) // No Arabic-language list, by Amir's choice.
    }

    @Test fun freeTv_showsEgyptByDefault() {
        assertEquals(listOf("A"), LiveSettings().visibleChannels(freeTv, channels).map { it.name })
    }

    @Test fun presetWithoutDefaultGroups_showsAll() {
        val eg = LivePresets.byId("iptv-eg")!!
        assertEquals(3, LiveSettings().visibleChannels(eg, channels).size)
    }

    @Test fun toggleGroup_addsAndRemoves() {
        var s = AppState.defaults().toggleGroup(freeTv, "Italy")
        assertEquals(setOf("Egypt", "Italy"), s.live.groupsFor(freeTv))
        s = s.toggleGroup(freeTv, "Egypt")
        assertEquals(listOf("B"), s.live.visibleChannels(freeTv, channels).map { it.name })
    }

    @Test fun togglePlaylist_keepsPresetOrder() {
        val s = AppState.defaults().togglePlaylist("iptv-sports").togglePlaylist("iptv-news")
        assertEquals(listOf("freetv", "iptv-eg", "iptv-news", "iptv-sports"), s.live.enabledPlaylists)
        assertEquals(listOf("freetv", "iptv-news", "iptv-sports"), s.togglePlaylist("iptv-eg").live.enabledPlaylists)
    }

    @Test fun oldStateFile_withoutLive_loadsDefaults() {
        val dir = Files.createTempDirectory("live").toFile()
        val f = File(dir, "state.json")
        f.writeText("""{"sites":[{"id":"cno","name":"cno.to","url":"https://cno.to/"}]}""")
        val s = StateStore(f).load()
        assertEquals(1, s.sites.size)
        assertEquals(LivePresets.defaultEnabled, s.live.enabledPlaylists)
        assertNull(s.live.lastChannelUrl)
        val saved = s.toggleGroup(freeTv, "Italy").recordChannel("freetv", "https://a/2.m3u8")
        StateStore(f).save(saved)
        assertEquals(saved, StateStore(f).load())
    }
}
