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

    @Test fun tooSmallDownload_isRejected_andOldFileKept() {
        val target = File(tmp.root, "easylist.txt").apply { writeText("||old.example^\n") }
        val download = File(tmp.root, "easylist.txt.tmp").apply { writeText((1..10).joinToString("\n") { "||a$it.com^" }) }
        assertFalse(acceptDownloadedList(download, target))
        assertEquals("||old.example^\n", target.readText())
        assertFalse(download.exists())
    }

    @Test fun goodDownload_replacesTarget() {
        val target = File(tmp.root, "easylist.txt").apply { writeText("||old.example^\n") }
        val download = File(tmp.root, "easylist.txt.tmp").apply { writeText((1..1500).joinToString("\n") { "||a$it.com^" }) }
        assertTrue(acceptDownloadedList(download, target))
        assertTrue(target.readText().startsWith("||a1.com^"))
        assertFalse(download.exists())
    }

    @Test fun htmlErrorPage_isRejected() {
        val target = File(tmp.root, "easylist.txt")
        val download = File(tmp.root, "x.tmp").apply { writeText("<!doctype html>" + "<p>error</p>\n".repeat(2000)) }
        assertFalse(acceptDownloadedList(download, target))
        assertFalse(target.exists())
    }

    @Test fun sources_coverAllBundledLists() {
        assertEquals(
            setOf("easylist.txt", "easyprivacy.txt", "ublock-filters.txt", "fanboy-annoyance.txt"),
            FilterSources.ALL.map { it.fileName }.toSet(),
        )
        assertTrue(FilterSources.ALL.all { it.url.startsWith("https://") })
    }
}
