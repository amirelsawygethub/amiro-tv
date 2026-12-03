package tv.amiro.core.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.amiro.core.filter.ResourceType

class BrowserLogicTest {
    @Test fun resourceTypes() {
        assertEquals(ResourceType.DOCUMENT, resourceTypeFor("https://a.com/", "text/html", isMainFrame = true))
        assertEquals(ResourceType.SUBDOCUMENT, resourceTypeFor("https://player.net/e/1", "text/html,application/xhtml+xml", isMainFrame = false))
        assertEquals(ResourceType.SCRIPT, resourceTypeFor("https://a.com/x.js?v=1", "*/*", false))
        assertEquals(ResourceType.STYLESHEET, resourceTypeFor("https://a.com/s", "text/css,*/*;q=0.1", false))
        assertEquals(ResourceType.IMAGE, resourceTypeFor("https://a.com/p", "image/avif,image/webp,*/*", false))
        assertEquals(ResourceType.IMAGE, resourceTypeFor("https://a.com/p.PNG", null, false))
        assertEquals(ResourceType.FONT, resourceTypeFor("https://a.com/f.woff2", "*/*", false))
        assertEquals(ResourceType.MEDIA, resourceTypeFor("https://cdn.com/v/index.m3u8", "*/*", false))
        assertEquals(ResourceType.MEDIA, resourceTypeFor("https://cdn.com/v/seg-1.ts", "*/*", false))
        assertEquals(ResourceType.XHR, resourceTypeFor("https://api.com/list", "application/json", false))
        assertEquals(ResourceType.XHR, resourceTypeFor("https://api.com/list", "*/*", false))
    }

    @Test fun backOrder() {
        assertEquals(BackAction.EXIT_FULLSCREEN, decideBack(isFullscreen = true, overlayShown = true, canGoBack = true))
        assertEquals(BackAction.HIDE_OVERLAY, decideBack(isFullscreen = false, overlayShown = true, canGoBack = true))
        assertEquals(BackAction.GO_BACK, decideBack(isFullscreen = false, overlayShown = false, canGoBack = true))
        assertEquals(BackAction.LEAVE, decideBack(isFullscreen = false, overlayShown = false, canGoBack = false))
    }

    @Test fun watchTracker_firesOncePerPageAfter10Seconds() {
        val t = WatchTracker()
        assertFalse(t.onProgress("https://cno.to/e1", 5.0))
        assertTrue(t.onProgress("https://cno.to/e1", 10.5))
        assertFalse(t.onProgress("https://cno.to/e1", 20.0))
        assertFalse(t.onProgress("https://cno.to/e2", 9.9))
        assertTrue(t.onProgress("https://cno.to/e2#x", 11.0))
    }

    @Test fun desktopUserAgent_removesMobileAndWebViewMarkers() {
        val ua = "Mozilla/5.0 (Linux; Android 12; BeyondTV4 Build/STT2.230118.001; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/120.0.6099.210 Mobile Safari/537.36"
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.6099.210 Safari/537.36",
            desktopUserAgent(ua),
        )
    }

    @Test fun cosmeticJs_escapesAndIsGuarded() {
        val js = cosmeticInjectionJs(".a{display:none!important}\ndiv[id^=\"pop\"]{display:none!important}")
        assertTrue(js.contains("\\\"pop\\\""))
        assertTrue(js.contains("insertRule"))
        assertTrue(js.contains("__amiroCss"))
        assertEquals("", cosmeticInjectionJs(""))
    }

    @Test fun clampCursor_nullBeforeLayout() {
        assertEquals(null, clampCursor(10f, 10f, 0f, 0f))
        assertEquals(0f to 1079f, clampCursor(-5f, 2000f, 1920f, 1080f))
    }
}
