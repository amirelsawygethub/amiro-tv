package tv.amiro.core.net

import org.junit.Assert.assertEquals
import org.junit.Test

class UrlNormalizerTest {
    private val needAddress = UrlResult.Invalid("Enter a web address like cno.to")

    @Test fun bareDomain() = assertEquals(UrlResult.Ok("https://cno.to/"), normalizeUserUrl("cno.to"))
    @Test fun spacesAndCase() = assertEquals(UrlResult.Ok("https://ok.ru/video"), normalizeUserUrl(" OK.RU/video "))
    @Test fun keepsHttp() = assertEquals(UrlResult.Ok("http://x.com/"), normalizeUserUrl("http://x.com"))
    @Test fun fixesMissingColon() = assertEquals(UrlResult.Ok("https://x.com/"), normalizeUserUrl("https//x.com"))
    @Test fun keepsPathCaseAndQuery() = assertEquals(UrlResult.Ok("https://fmoviess.org/Movie?id=A1"), normalizeUserUrl("FMOVIESS.org/Movie?id=A1"))
    @Test fun noDot() = assertEquals(needAddress, normalizeUserUrl("x"))
    @Test fun empty() = assertEquals(needAddress, normalizeUserUrl(""))
    @Test fun innerSpace() = assertEquals(needAddress, normalizeUserUrl("cno to"))
    @Test fun otherScheme() = assertEquals(UrlResult.Invalid("Only web addresses (http or https) are supported"), normalizeUserUrl("ftp://a.com"))

    @Test fun doubleDot_rejected() = assertEquals(needAddress, normalizeUserUrl("cno..to"))
    @Test fun leadingHyphen_rejected() = assertEquals(needAddress, normalizeUserUrl("-cno.to"))
    @Test fun trailingHyphenLabel_rejected() = assertEquals(needAddress, normalizeUserUrl("a-.to"))
    @Test fun numericTld_rejected() = assertEquals(needAddress, normalizeUserUrl("cno.1"))
    @Test fun badPort_rejected() = assertEquals(needAddress, normalizeUserUrl("cno.to:abc"))
    @Test fun unicodeHost_rejected() = assertEquals(needAddress, normalizeUserUrl("пример.рф"))
    @Test fun singleSlashScheme_repaired() = assertEquals(UrlResult.Ok("https://cno.to/"), normalizeUserUrl("https:/cno.to"))
    @Test fun trailingDot_repaired() = assertEquals(UrlResult.Ok("https://cno.to/"), normalizeUserUrl("cno.to."))
    @Test fun okAlwaysHasHost() {
        listOf("cno.to", "ok.ru/video", "http://x.com", "a.b.co.uk/x?y=1", "cno.to:8443/a").forEach {
            val r = normalizeUserUrl(it)
            assert(r is UrlResult.Ok && hostOf(r.url) != null) { "$it -> $r" }
        }
    }
}
