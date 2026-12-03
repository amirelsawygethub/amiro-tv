package tv.amiro.core.filter

import org.junit.Assert.assertTrue
import org.junit.Test

class FilterEnginePerfTest {
    @Test fun buildsLargeListsFastAndMatchesFast() {
        val lines = (0 until 120_000).map { i ->
            when (i % 3) {
                0 -> "||host$i.com^"
                1 -> "/path$i/*/ad^"
                else -> "##.ad$i"
            }
        }
        val t0 = System.nanoTime()
        val e = FilterEngine.build(listOf(lines.asSequence()))
        val buildMs = (System.nanoTime() - t0) / 1_000_000
        assertTrue("build took $buildMs ms", buildMs < 3000)

        val urls = (0 until 10_000).map { "https://cdn$it.site.com/static/path${it * 7}/x/ad?v=$it" }
        repeat(2_000) { e.shouldBlock(urls[it], "https://cno.to/", ResourceType.SCRIPT) } // warm up
        val t1 = System.nanoTime()
        for (u in urls) e.shouldBlock(u, "https://cno.to/", ResourceType.SCRIPT)
        val avgMicros = (System.nanoTime() - t1) / 1_000.0 / urls.size
        assertTrue("avg $avgMicros µs", avgMicros < 50)
    }
}
