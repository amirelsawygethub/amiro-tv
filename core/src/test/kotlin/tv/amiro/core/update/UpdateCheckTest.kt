package tv.amiro.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckTest {
    private fun fixture() = javaClass.getResource("/release-latest.json")!!.readText()

    @Test fun parse_picksApkAsset() =
        assertEquals(ReleaseInfo("1.2.0", "https://example.com/amiro-tv-1.2.0.apk", "Bug fixes"), parseLatestRelease(fixture()))

    @Test fun parse_noApk_null() = assertNull(parseLatestRelease("""{"tag_name":"v1.0.0","assets":[]}"""))
    @Test fun parse_garbage_null() = assertNull(parseLatestRelease("{nope"))

    @Test fun isNewer_numeric() = assertTrue(isNewer("1.10.0", "1.9.9"))
    @Test fun isNewer_equal() = assertFalse(isNewer("1.2.0", "1.2.0"))
    @Test fun isNewer_garbage() = assertFalse(isNewer("garbage", "1.0.0"))
    @Test fun isNewer_ignoresSuffix() = assertFalse(isNewer("1.2.0-beta", "1.2.0"))

    @Test fun shouldCheck_after24h() {
        val day = 24L * 60 * 60 * 1000
        assertTrue(shouldCheck(now = day + 1, lastCheckAt = 0))
        assertFalse(shouldCheck(now = day - 1, lastCheckAt = 0))
    }
}
