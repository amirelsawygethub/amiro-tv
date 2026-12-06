package tv.amiro.core.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.amiro.core.model.AppState
import tv.amiro.core.model.Site
import tv.amiro.core.model.WatchEntry

class LibraryTest {
    private val base = AppState.defaults()
    private fun entry(url: String, site: String = "cno", at: Long = 1) = WatchEntry(url, site, "T $url", null, at)

    @Test fun recordWatch_addsToFront() {
        val s = base.recordWatch(entry("https://cno.to/a", at = 1)).recordWatch(entry("https://cno.to/b", at = 2))
        assertEquals(listOf("https://cno.to/b", "https://cno.to/a"), s.continueWatching.map { it.url })
    }

    @Test fun recordWatch_dedupesIgnoringFragment() {
        val s = base.recordWatch(entry("https://cno.to/a#t=10", at = 1))
            .recordWatch(entry("https://cno.to/b", at = 2))
            .recordWatch(entry("https://cno.to/a#t=123", at = 3))
        assertEquals(listOf("https://cno.to/a#t=123", "https://cno.to/b"), s.continueWatching.map { it.url })
    }

    @Test fun recordWatch_capsAt30() {
        var s = base
        repeat(35) { s = s.recordWatch(entry("https://cno.to/$it", at = it.toLong())) }
        assertEquals(30, s.continueWatching.size)
        assertEquals("https://cno.to/34", s.continueWatching.first().url)
    }

    @Test fun toggleMyList_addsThenRemoves() {
        val e = entry("https://cno.to/a")
        val added = base.toggleMyList(e)
        assertTrue(added.isInMyList("https://cno.to/a"))
        assertFalse(added.toggleMyList(e).isInMyList("https://cno.to/a"))
    }

    @Test fun toggleMyList_capsAt100() {
        var s = base
        repeat(105) { s = s.toggleMyList(entry("https://cno.to/$it")) }
        assertEquals(100, s.myList.size)
    }

    @Test fun removeSite_cascadesEntries() {
        val s = base.recordWatch(entry("https://cno.to/a")).toggleMyList(entry("https://cno.to/b"))
            .recordWatch(entry("https://ok.ru/v", site = "okru")).removeSite("cno")
        assertEquals(listOf("okru"), s.sites.map { it.id })
        assertEquals(listOf("https://ok.ru/v"), s.continueWatching.map { it.url })
        assertTrue(s.myList.isEmpty())
    }

    @Test fun moveSite_movesAndClamps() {
        assertEquals(listOf("okru", "cno"), base.moveSite("okru", -1).sites.map { it.id })
        assertEquals(listOf("cno", "okru"), base.moveSite("cno", -1).sites.map { it.id })
        assertEquals(listOf("okru", "cno"), base.moveSite("cno", 5).sites.map { it.id })
    }

    @Test fun upsertSite_addsAndReplaces() {
        val added = base.upsertSite(Site("x", "x.com", "https://x.com/"))
        assertEquals(listOf("cno", "okru", "x"), added.sites.map { it.id })
        val replaced = added.upsertSite(Site("cno", "Cinema", "https://cno.to/"))
        assertEquals("Cinema", replaced.sites.first().name)
        assertEquals(3, replaced.sites.size)
    }

    @Test fun featured_prefersContinueWatching() {
        assertNull(base.featured())
        val withList = base.toggleMyList(entry("https://cno.to/l"))
        assertEquals("https://cno.to/l", withList.featured()?.url)
        assertEquals("https://cno.to/w", withList.recordWatch(entry("https://cno.to/w")).featured()?.url)
    }

    @Test fun clearHistory_emptiesContinueWatchingOnly() {
        val s = base.recordWatch(entry("https://cno.to/a")).toggleMyList(entry("https://cno.to/b")).clearHistory()
        assertTrue(s.continueWatching.isEmpty())
        assertEquals(1, s.myList.size)
    }
}
