package tv.amiro.core.filter

import org.junit.Assert.assertTrue
import org.junit.Test

class FilterEnginePerfTest {
    @Test fun bigListBuildsAndMatchesFast() {
        val rules = (0 until 120_000).map {
            when (it % 3) {
                0 -> "||host$it.com^"
                1 -> "/path$it/*"
                else -> "##.ad$it"
            }
        }
        val t0 = System.nanoTime()
        val e = FilterEngine.build(listOf(rules.asSequence()))
        val buildMs = (System.nanoTime() - t0) / 1_000_000
        assertTrue("build took $buildMs ms", buildMs < 3000)

        val urls = (0 until 10_000).map { "https://cdn$it.example.com/assets/path${it * 7}/file$it.js?v=$it" }
        repeat(2_000) { e.shouldBlock(urls[it], "https://cno.to/", ResourceType.SCRIPT) } // warm-up
        val t1 = System.nanoTime()
        for (u in urls) e.shouldBlock(u, "https://cno.to/", ResourceType.SCRIPT)
        val avgMicros = (System.nanoTime() - t1) / 1_000.0 / urls.size
        assertTrue("avg $avgMicros us", avgMicros < 50)
    }
}
