package tv.amiro.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainsTest {
    @Test fun registrable() {
        assertEquals("ok.ru", registrableDomain("www.ok.ru"))
        assertEquals("ok.ru", registrableDomain("m.ok.ru"))
        assertEquals("b.co.uk", registrableDomain("a.b.co.uk"))
        assertEquals("news.com.eg", registrableDomain("news.com.eg"))
        assertEquals("example.com.eg", registrableDomain("cdn.example.com.eg"))
        assertEquals("cno.to", registrableDomain("cno.to"))
        assertEquals("10.0.0.1", registrableDomain("10.0.0.1"))
    }

    @Test fun sameSite() {
        assertTrue(isSameSite("vd.cno.to", "cno.to"))
        assertFalse(isSameSite("ok.ru", "ads.net"))
    }

    @Test fun host() {
        assertEquals("ok.ru", hostOf("https://OK.ru:443/video?x=1"))
        assertNull(hostOf("not a url"))
        assertNull(hostOf("about:blank"))
    }
}
