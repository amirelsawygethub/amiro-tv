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
}
