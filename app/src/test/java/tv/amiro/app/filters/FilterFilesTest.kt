package tv.amiro.app.filters

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FilterFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun bigList(n: Int) = (0 until n).joinToString("\n") { "||ads$it.example^" }

    @Test fun tinyDownload_isRejected_andOldFileKept() {
        val dir = tmp.newFolder("filters")
        File(dir, "easylist.txt").writeText(bigList(2000))
        val installer = FilterFileInstaller(dir)
        assertFalse(installer.install("easylist.txt", (0 until 10).joinToString("\n") { "||x$it.com^" }))
        assertEquals(2000, File(dir, "easylist.txt").readLines().size)
        assertFalse(File(dir, "easylist.txt.tmp").exists())
    }

    @Test fun goodDownload_replacesFile() {
        val dir = tmp.newFolder("filters")
        val installer = FilterFileInstaller(dir)
        assertTrue(installer.install("easylist.txt", bigList(1500)))
        assertEquals(1500, File(dir, "easylist.txt").readLines().size)
        assertFalse(File(dir, "easylist.txt.tmp").exists())
    }

    @Test fun htmlErrorPage_isRejected() {
        val dir = tmp.newFolder("filters")
        assertFalse(FilterFileInstaller(dir).install("easylist.txt", "<html>" + "<p>error</p>\n".repeat(3000) + "</html>"))
    }
}
