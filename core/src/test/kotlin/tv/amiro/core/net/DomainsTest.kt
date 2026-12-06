package tv.amiro.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainsTest {
    @Test fun registrable_www() = assertEquals("ok.ru", registrableDomain("www.ok.ru"))
    @Test fun registrable_m() = assertEquals("ok.ru", registrableDomain("m.ok.ru"))
    @Test fun registrable_coUk() = assertEquals("b.co.uk", registrableDomain("a.b.co.uk"))
    @Test fun registrable_comEg() = assertEquals("news.com.eg", registrableDomain("news.com.eg"))
    @Test fun registrable_comEgSub() = assertEquals("example.com.eg", registrableDomain("cdn.example.com.eg"))
    @Test fun registrable_plain() = assertEquals("cno.to", registrableDomain("cno.to"))
    @Test fun registrable_ip() = assertEquals("192.168.1.5", registrableDomain("192.168.1.5"))
    @Test fun sameSite_sub() = assertTrue(isSameSite("vd.cno.to", "cno.to"))
    @Test fun sameSite_different() = assertFalse(isSameSite("ok.ru", "ads.net"))
    @Test fun hostOf_lowercaseNoPort() = assertEquals("ok.ru", hostOf("https://OK.ru:8443/video?x=1"))
    @Test fun hostOf_garbage() = assertNull(hostOf("not a url"))
}
