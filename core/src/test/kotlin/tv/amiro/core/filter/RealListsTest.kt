package tv.amiro.core.filter

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Runs against real downloaded lists when AMIRO_FILTER_DIR is set (CI sets it after downloading). */
class RealListsTest {
    @Test fun realListsBlockKnownAdsAndKeepSitesWorking() {
        val dir = System.getenv("AMIRO_FILTER_DIR")?.let(::File)
        assumeTrue(dir != null && dir.isDirectory)
        val files = listOf("easylist.txt", "easyprivacy.txt", "ublock-filters.txt").map { File(dir, it) }.filter { it.exists() }
        assumeTrue(files.isNotEmpty())
        val t0 = System.nanoTime()
        val e = FilterEngine.build(files.map { f -> f.bufferedReader().lineSequence() })
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("real lists: ${e.networkRuleCount} network rules in $ms ms")
        assertTrue("build took $ms ms", ms < 3000)
        assertTrue(e.networkRuleCount > 20_000)
        val page = "https://cno.to/watch/1"
        assertTrue(e.shouldBlock("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", page, ResourceType.SCRIPT))
        assertTrue(e.shouldBlock("https://www.google-analytics.com/analytics.js", page, ResourceType.SCRIPT))
        assertTrue(e.shouldBlock("https://securepubads.g.doubleclick.net/tag/js/gpt.js", page, ResourceType.SCRIPT))
        assertFalse(e.shouldBlock("https://cno.to/assets/app.js", page, ResourceType.SCRIPT))
        assertFalse(e.shouldBlock("https://ok.ru/video/123", "https://ok.ru/video", ResourceType.SUBDOCUMENT))
        assertFalse(e.shouldBlock("https://vd123.mycdn.me/video.mp4", "https://ok.ru/video/1", ResourceType.MEDIA))
        assertTrue(e.cosmeticCss("cno.to").length > 1000)
    }
}
