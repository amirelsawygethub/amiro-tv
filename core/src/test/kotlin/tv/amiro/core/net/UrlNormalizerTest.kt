package tv.amiro.core.net

import org.junit.Assert.assertEquals
import org.junit.Test

class UrlNormalizerTest {
    @Test fun bareHost_getsHttpsAndSlash() = assertEquals(UrlResult.Ok("https://cno.to/"), normalizeUserUrl("cno.to"))
    @Test fun spacesAndCase_cleaned() = assertEquals(UrlResult.Ok("https://ok.ru/video"), normalizeUserUrl(" OK.RU/video "))
    @Test fun httpKept() = assertEquals(UrlResult.Ok("http://x.com/"), normalizeUserUrl("http://x.com"))
    @Test fun missingColon_fixed() = assertEquals(UrlResult.Ok("https://x.com/"), normalizeUserUrl("https//x.com"))
    @Test fun noDot_invalid() = assertEquals(UrlResult.Invalid("Enter a web address like cno.to"), normalizeUserUrl("x"))
    @Test fun empty_invalid() = assertEquals(UrlResult.Invalid("Enter a web address like cno.to"), normalizeUserUrl(""))
    @Test fun ftp_invalid() = assertEquals(UrlResult.Invalid("Only web addresses (http or https) are supported"), normalizeUserUrl("ftp://a.com"))
}
