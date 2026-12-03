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

    private fun store() = StateStore(File(tmp.root, "state.json"))

    @Test fun load_missingFile_returnsDefaults() {
        val s = store().load()
        assertEquals(listOf("cno.to", "ok.ru"), s.sites.map { it.name })
        assertEquals(listOf("https://cno.to/", "https://ok.ru/video"), s.sites.map { it.url })
        assertEquals(listOf("cno", "okru"), s.sites.map { it.id })
    }

    @Test fun saveThenLoad_roundTrips() {
        val st = store()
        val state = AppState.defaults().copy(
            continueWatching = listOf(WatchEntry("https://ok.ru/video/1", "okru", "Ep 1", null, 42L)),
        ).let { it.copy(sites = it.sites.map { s -> s.copy(blockLevel = BlockLevel.STRICT) }) }
        st.save(state)
        assertEquals(state, st.load())
    }

    @Test fun load_corruptFile_returnsDefaults_andKeepsBackup() {
        File(tmp.root, "state.json").writeText("{garbage")
        val s = store().load()
        assertEquals(AppState.defaults(), s)
        assertTrue(File(tmp.root, "state.json.bak").exists())
        assertEquals("{garbage", File(tmp.root, "state.json.bak").readText())
    }

    @Test fun save_isAtomic() {
        store().save(AppState.defaults())
        assertFalse(File(tmp.root, "state.json.tmp").exists())
        assertTrue(File(tmp.root, "state.json").exists())
    }

    @Test fun load_unknownFields_ignored() {
        File(tmp.root, "state.json").writeText(
            """{"sites":[{"id":"x","name":"X","url":"https://x.com/","futureField":1}],"alsoNew":true}""",
        )
        val s = store().load()
        assertEquals("X", s.sites.single().name)
    }
}
