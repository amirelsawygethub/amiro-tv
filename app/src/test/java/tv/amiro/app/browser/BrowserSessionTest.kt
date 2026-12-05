package tv.amiro.app.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import tv.amiro.core.filter.FilterEngine
import tv.amiro.core.filter.FilterSet
import tv.amiro.core.model.Site
import tv.amiro.core.nav.NavDecision.ALLOW
import tv.amiro.core.nav.NavDecision.BLOCK_REDIRECT

class BrowserSessionTest {
    private val site = Site("cno", "CNO", "https://cno.to/")
    private fun session(now: () -> Long = { 1_000L }) =
        BrowserSession(site, { FilterSet(FilterEngine.EMPTY, FilterEngine.EMPTY, FilterEngine.EMPTY) }, now).apply { onPageStarted("https://cno.to/movie/1") }

    @Test fun linkTheUserChose_opensOnAnotherSite() {
        val s = session()
        s.onUserTap("https://server2.net/e/1#t")
        assertEquals(ALLOW, s.decideNavigation("https://server2.net/e/1", isRedirect = false, hasGesture = true))
    }

    @Test fun differentUrlAfterTap_stillBlocked() {
        val s = session()
        s.onUserTap("https://server2.net/e/1")
        assertEquals(BLOCK_REDIRECT, s.decideNavigation("https://ads.net/x", isRedirect = false, hasGesture = true))
    }

    @Test fun tapWithoutGesture_orAsRedirect_stillBlocked() {
        val s = session()
        s.onUserTap("https://server2.net/e/1")
        assertEquals(BLOCK_REDIRECT, s.decideNavigation("https://server2.net/e/1", isRedirect = false, hasGesture = false))
        assertEquals(BLOCK_REDIRECT, s.decideNavigation("https://server2.net/e/1", isRedirect = true, hasGesture = true))
    }

    @Test fun staleTap_expires() {
        var t = 1_000L
        val s = session { t }
        s.onUserTap("https://server2.net/e/1")
        t += 10_000
        assertEquals(BLOCK_REDIRECT, s.decideNavigation("https://server2.net/e/1", isRedirect = false, hasGesture = true))
    }

    @Test fun rendererDyingTwiceQuickly_showsErrorInsteadOfReloadingForever() {
        var t = 1_000L
        val s = session { t }
        s.onRendererGone()
        assertEquals(null, s.error.value)
        t += 20_000
        s.onRendererGone()
        assertEquals("This page keeps crashing", s.error.value?.title)
        assertEquals("https://cno.to/movie/1", s.error.value?.url)
    }

    @Test fun rendererDyingRarely_reloadsSilently() {
        var t = 1_000L
        val s = session { t }
        s.onRendererGone()
        t += 120_000
        s.onRendererGone()
        assertEquals(null, s.error.value)
    }

    @Test fun fingerTapOnLink_opensOtherSite() {
        var t = 1_000L
        val s = session { t }
        s.onPageTouch()
        t += 120
        s.onPageTapHref("https://server2.net/e/1")
        assertEquals(ALLOW, s.decideNavigation("https://server2.net/e/1", isRedirect = false, hasGesture = true))
    }

    @Test fun tapReportWithoutRealTouch_isIgnored() {
        var t = 1_000L
        val s = session { t }
        s.onPageTapHref("https://ads.net/x") // a page script posting a fake tap
        assertEquals(BLOCK_REDIRECT, s.decideNavigation("https://ads.net/x", isRedirect = false, hasGesture = true))
        s.onPageTouch()
        t += 5_000
        s.onPageTapHref("https://ads.net/x") // long after the finger lifted
        assertEquals(BLOCK_REDIRECT, s.decideNavigation("https://ads.net/x", isRedirect = false, hasGesture = true))
    }

    @Test fun rendererGone_endsPseudoFullscreen() {
        val s = session()
        s.setPseudoFullscreen(true)
        s.onRendererGone()
        assertFalse(s.pseudoFullscreen.value)
        assertEquals(1, s.rendererGeneration.value)
    }
}

class ClickPointParseTest {
    @Test fun decodesEvaluateJavascriptResult() {
        val p = parsePoint("\"{\\\"x\\\":120.5,\\\"y\\\":40,\\\"href\\\":\\\"https://a.net/x?q=\\\\\\\"1\\\\\\\"\\\"}\"")!!
        assertEquals(120.5f, p.x)
        assertEquals(40f, p.y)
        assertEquals("https://a.net/x?q=\"1\"", p.href)
    }

    @Test fun nullHrefAndNullResult() {
        assertEquals(null, parsePoint("\"{\\\"x\\\":1,\\\"y\\\":2,\\\"href\\\":null}\"")!!.href)
        assertEquals(null, parsePoint("null"))
        assertEquals(null, parseJsString("null"))
        assertEquals("https://a.net/", parseJsString("\"https://a.net/\""))
    }
}
