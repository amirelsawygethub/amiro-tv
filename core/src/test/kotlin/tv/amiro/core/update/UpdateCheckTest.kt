package tv.amiro.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckTest {
    private val json = """
        {"tag_name":"v1.2.0","name":"Amiro TV 1.2.0","body":"Faster home screen","extra":1,
         "assets":[{"name":"notes.txt","browser_download_url":"https://github.com/a/b/releases/download/v1.2.0/notes.txt"},
                   {"name":"amiro-tv-1.2.0.apk","browser_download_url":"https://github.com/a/b/releases/download/v1.2.0/amiro-tv-1.2.0.apk"}]}
    """.trimIndent()

    @Test fun parsesLatestRelease() {
        assertEquals(
            ReleaseInfo("1.2.0", "https://github.com/a/b/releases/download/v1.2.0/amiro-tv-1.2.0.apk", "Faster home screen"),
            parseLatestRelease(json),
        )
    }

    @Test fun noApk_returnsNull() = assertNull(parseLatestRelease("""{"tag_name":"v1","assets":[]}"""))
    @Test fun garbage_returnsNull() = assertNull(parseLatestRelease("not json"))
    @Test fun nullBody_isEmptyNotes() = assertEquals("", parseLatestRelease("""{"tag_name":"v2.0.0","body":null,"assets":[{"name":"a.apk","browser_download_url":"https://x/a.apk"}]}""")?.notes)

    @Test fun versionComparison() {
        assertTrue(isNewer("1.10.0", "1.9.9"))
        assertFalse(isNewer("1.2.0", "1.2.0"))
        assertFalse(isNewer("garbage", "1.0.0"))
        assertTrue(isNewer("1.2.1-beta", "1.2.0"))
        assertTrue(isNewer("2", "1.9"))
        assertFalse(isNewer("1.0", "1.0.0"))
    }

    @Test fun checksAtMostDaily() {
        val day = 24L * 60 * 60 * 1000
        assertTrue(shouldCheck(now = day + 1, lastCheckAt = 0))
        assertFalse(shouldCheck(now = day - 1, lastCheckAt = 0))
        assertTrue(shouldCheck(now = 5, lastCheckAt = 10)) // clock went backwards
    }
}
