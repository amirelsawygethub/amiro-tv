package tv.amiro.core.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import tv.amiro.core.model.AppState
import tv.amiro.core.model.BlockLevel
import tv.amiro.core.model.WatchEntry
import java.io.File

class StateStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file() = File(tmp.root, "state.json")

    @Test fun load_missingFile_returnsDefaults() {
        val state = StateStore(file()).load()
        assertEquals(listOf("cno.to", "ok.ru"), state.sites.map { it.name })
        assertEquals(listOf("https://cno.to/", "https://ok.ru/video"), state.sites.map { it.url })
        assertEquals(listOf("cno", "okru"), state.sites.map { it.id })
    }

    @Test fun saveThenLoad_roundTrips() {
        val store = StateStore(file())
        val original = AppState.defaults().copy(
            sites = AppState.defaults().sites.map { it.copy(blockLevel = BlockLevel.STRICT, trustedHosts = setOf("player.net")) },
            continueWatching = listOf(WatchEntry("https://cno.to/a", "cno", "A", null, 42L)),
        )
        store.save(original)
        assertEquals(original, StateStore(file()).load())
    }

    @Test fun load_corruptFile_returnsDefaults_andKeepsBackup() {
        file().writeText("{garbage")
        val state = StateStore(file()).load()
        assertEquals(AppState.defaults(), state)
        val bak = File(tmp.root, "state.json.bak")
        assertTrue(bak.exists())
        assertEquals("{garbage", bak.readText())
    }

    @Test fun save_isAtomic() {
        StateStore(file()).save(AppState.defaults())
        assertTrue(file().exists())
        assertFalse(File(tmp.root, "state.json.tmp").exists())
    }

    @Test fun load_unknownFields_ignored() {
        StateStore(file()).save(AppState.defaults())
        val withExtra = file().readText().replaceFirst("{", "{\"futureField\":123,")
        file().writeText(withExtra)
        assertEquals(AppState.defaults(), StateStore(file()).load())
    }
}
