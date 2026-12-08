package tv.amiro.core.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class FilterSnapshotTest {
    private val page = "https://www.cno.to/watch"
    private val rules = listOf(
        "||ads.example.com^", "@@||ads.example.com/ok^", "/banner/*\$image,third-party", "|https://track.",
        "pixel.gif|", "||cdn.x.com^\$script,domain=cno.to|~sub.cno.to,important", "##.ad-banner",
        "##[id^=\"div-gpt\"]", "cno.to,~m.cno.to##.cno-ad", "cno.to#@#.ad-banner", "@@||quiet.org^\$generichide",
    )

    private fun bytes(e: FilterEngine, fp: String = "fp") =
        ByteArrayOutputStream().also { FilterSnapshot.write(e, fp, it) }.toByteArray()

    @Test fun roundTrip_keepsBehaviour() {
        val original = FilterEngine.build(listOf(rules.asSequence()))
        val copy = FilterSnapshot.read(ByteArrayInputStream(bytes(original)), "fp")!!
        assertEquals(original.networkRuleCount, copy.networkRuleCount)
        val urls = listOf(
            "https://ads.example.com/x.js" to ResourceType.SCRIPT,
            "https://ads.example.com/ok/1" to ResourceType.SCRIPT,
            "https://img.other.net/banner/1.png" to ResourceType.IMAGE,
            "https://track.example.org/p" to ResourceType.XHR,
            "https://a.com/pixel.gif" to ResourceType.IMAGE,
            "https://cdn.x.com/lib.js" to ResourceType.SCRIPT,
            "https://safe.example.net/app.js" to ResourceType.SCRIPT,
        )
        for ((u, t) in urls) assertEquals(u, original.shouldBlock(u, page, t), copy.shouldBlock(u, page, t))
        for (host in listOf("www.cno.to", "ok.ru", "quiet.org")) {
            assertEquals(original.cosmeticCss(host), copy.cosmeticCss(host))
            assertEquals(original.genericSelectorsFor(host, listOf(".ad-banner")), copy.genericSelectorsFor(host, listOf(".ad-banner")))
        }
        assertTrue(copy.shouldBlock("https://ads.example.com/x.js", page, ResourceType.SCRIPT))
        assertFalse(copy.shouldBlock("https://safe.example.net/app.js", page, ResourceType.SCRIPT))
    }

    @Test fun read_rejectsOtherFingerprintAndDamage() {
        val b = bytes(FilterEngine.build(listOf(rules.asSequence())))
        assertNull(FilterSnapshot.read(ByteArrayInputStream(b), "other"))
        assertNull(FilterSnapshot.read(ByteArrayInputStream(b.copyOf(b.size - 3)), "fp"))
        assertNull(FilterSnapshot.read(ByteArrayInputStream(ByteArray(0)), "fp"))
    }
}
