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
    private fun w(url: String, t: Long = 1, site: String = "cno") = WatchEntry(url, site, "T$url", null, t)
    private val base = AppState.defaults()

    @Test fun recordWatch_movesToFront_andDedupesIgnoringFragment() {
        val s = base.recordWatch(w("https://cno.to/a", 1)).recordWatch(w("https://cno.to/b", 2)).recordWatch(w("https://cno.to/a#t=123", 3))
        assertEquals(listOf("https://cno.to/a#t=123", "https://cno.to/b"), s.continueWatching.map { it.url })
    }

    @Test fun recordWatch_capsAt30() {
        var s = base
        repeat(35) { s = s.recordWatch(w("https://cno.to/$it", it.toLong())) }
        assertEquals(30, s.continueWatching.size)
        assertEquals("https://cno.to/34", s.continueWatching.first().url)
    }

    @Test fun toggleMyList_addsThenRemoves_andCapsAt100() {
        val e = w("https://ok.ru/video/1", site = "okru")
        val added = base.toggleMyList(e)
        assertTrue(added.isInMyList("https://ok.ru/video/1"))
        assertTrue(added.isInMyList("https://ok.ru/video/1#x"))
        assertFalse(added.toggleMyList(e).isInMyList("https://ok.ru/video/1"))
        var s = base
        repeat(105) { s = s.toggleMyList(w("https://cno.to/$it")) }
        assertEquals(100, s.myList.size)
    }

    @Test fun removeSite_cascadesEntries() {
        val s = base.recordWatch(w("https://cno.to/a")).toggleMyList(w("https://cno.to/b")).recordWatch(w("https://ok.ru/v", site = "okru"))
            .removeSite("cno")
        assertEquals(listOf("okru"), s.sites.map { it.id })
        assertEquals(listOf("okru"), s.continueWatching.map { it.siteId })
        assertTrue(s.myList.isEmpty())
    }

    @Test fun moveSite_clamped() {
        assertEquals(listOf("cno", "okru"), base.moveSite("cno", -1).sites.map { it.id })
        assertEquals(listOf("okru", "cno"), base.moveSite("cno", 1).sites.map { it.id })
        assertEquals(listOf("okru", "cno"), base.moveSite("cno", 5).sites.map { it.id })
        assertEquals(base, base.moveSite("missing", 1))
    }

    @Test fun upsertSite_replacesOrAppends() {
        val edited = base.upsertSite(base.sites[0].copy(name = "CNO"))
        assertEquals(listOf("CNO", "ok.ru"), edited.sites.map { it.name })
        val added = base.upsertSite(Site("new", "fmoviess.org", "https://fmoviess.org/"))
        assertEquals(listOf("cno", "okru", "new"), added.sites.map { it.id })
    }

    @Test fun featured_prefersContinueWatching_thenMyList() {
        assertNull(base.featured())
        assertEquals("https://cno.to/m", base.toggleMyList(w("https://cno.to/m")).featured()?.url)
        assertEquals("https://cno.to/c", base.toggleMyList(w("https://cno.to/m")).recordWatch(w("https://cno.to/c")).featured()?.url)
    }

    @Test fun clearHistory_keepsMyList() {
        val s = base.recordWatch(w("https://cno.to/a")).toggleMyList(w("https://cno.to/b")).clearHistory()
        assertTrue(s.continueWatching.isEmpty())
        assertEquals(1, s.myList.size)
    }

    @Test fun removeEntry_fromEitherRow() {
        val s = base.recordWatch(w("https://cno.to/a")).toggleMyList(w("https://cno.to/a"))
        assertTrue(s.removeFromContinueWatching("https://cno.to/a").continueWatching.isEmpty())
        assertTrue(s.removeFromMyList("https://cno.to/a").myList.isEmpty())
    }

    @Test fun newSiteId_isUnique() {
        val id = base.newSiteId()
        assertFalse(base.sites.any { it.id == id })
    }
}
