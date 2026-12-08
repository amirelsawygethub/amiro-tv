package tv.amiro.core.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterEngineTest {
    private fun engine(vararg lines: String) = FilterEngine.build(listOf(lines.asSequence()))
    private val page = "https://cno.to/watch"

    @Test fun hostAnchor_blocksHostAndSubdomains() {
        val e = engine("||ads.example^")
        assertTrue(e.shouldBlock("https://ads.example/x.js", page, ResourceType.SCRIPT))
        assertTrue(e.shouldBlock("https://sub.ads.example/a", page, ResourceType.IMAGE))
        assertFalse(e.shouldBlock("https://notads.example/", page, ResourceType.SCRIPT))
    }

    @Test fun exception_wins() {
        val e = engine("||ads.example^", "@@||ads.example/ok^")
        assertFalse(e.shouldBlock("https://ads.example/ok/1.js", page, ResourceType.SCRIPT))
        assertTrue(e.shouldBlock("https://ads.example/bad/1.js", page, ResourceType.SCRIPT))
    }

    @Test fun important_beatsException() {
        val e = engine("||ads.example^\$important", "@@||ads.example/ok^")
        assertTrue(e.shouldBlock("https://ads.example/ok/1.js", page, ResourceType.SCRIPT))
    }

    @Test fun wildcardAndSeparator() {
        val e = engine("/banner/*/img^")
        assertTrue(e.shouldBlock("https://x.com/banner/1/img?x", page, ResourceType.IMAGE))
        assertFalse(e.shouldBlock("https://x.com/banner/1/imgx", page, ResourceType.IMAGE))
    }

    @Test fun separator_matchesEndOfUrl() {
        assertTrue(engine("||ads.example^").shouldBlock("https://ads.example", page, ResourceType.SCRIPT))
    }

    @Test fun thirdParty_option() {
        val e = engine("||tracker.net^\$third-party")
        assertTrue(e.shouldBlock("https://tracker.net/p", "https://cno.to/", ResourceType.SCRIPT))
        assertFalse(e.shouldBlock("https://tracker.net/p", "https://tracker.net/", ResourceType.SCRIPT))
    }

    @Test fun domain_option() {
        val e = engine("||cdn.net/ad^\$domain=cno.to")
        assertTrue(e.shouldBlock("https://cdn.net/ad/1", "https://www.cno.to/", ResourceType.SCRIPT))
        assertFalse(e.shouldBlock("https://cdn.net/ad/1", "https://ok.ru/", ResourceType.SCRIPT))
    }

    @Test fun domain_negation() {
        val e = engine("||cdn.net/ad^\$domain=~ok.ru")
        assertTrue(e.shouldBlock("https://cdn.net/ad/1", "https://cno.to/", ResourceType.SCRIPT))
        assertFalse(e.shouldBlock("https://cdn.net/ad/1", "https://ok.ru/", ResourceType.SCRIPT))
    }

    @Test fun typeOption_limitsTypes() {
        val e = engine("||cdn.net^\$script")
        assertTrue(e.shouldBlock("https://cdn.net/a", page, ResourceType.SCRIPT))
        assertFalse(e.shouldBlock("https://cdn.net/a", page, ResourceType.IMAGE))
    }

    @Test fun negatedTypeOption() {
        val e = engine("||cdn.net^\$~script")
        assertFalse(e.shouldBlock("https://cdn.net/a", page, ResourceType.SCRIPT))
        assertTrue(e.shouldBlock("https://cdn.net/a", page, ResourceType.IMAGE))
    }

    @Test fun startAndEndAnchors() {
        val e = engine("|https://bad.example/", "swf|")
        assertTrue(e.shouldBlock("https://bad.example/x", page, ResourceType.OTHER))
        assertFalse(e.shouldBlock("https://good.example/?u=https://bad.example/", page, ResourceType.OTHER))
        assertTrue(e.shouldBlock("https://x.com/movie.swf", page, ResourceType.OTHER))
        assertFalse(e.shouldBlock("https://x.com/movie.swf?x", page, ResourceType.OTHER))
    }

    @Test fun malformedAndUnsupported_skippedWithoutThrowing() {
        val e = engine("||", "\$\$\$", "##", "! comment", "[Adblock Plus 2.0]", "/regex.*/", "||a.com^\$redirect=noop.js",
            "||b.com^\$csp=script-src", "example.com##+js(nobab)", "example.com#?#div:has-text(Ad)", "example.com#@#.ad", "||c.com^\$popup")
        assertEquals(0, e.networkRuleCount)
        assertFalse(e.shouldBlock("https://a.com/x", page, ResourceType.SCRIPT))
    }

    @Test fun cosmetic_baseCssHasSpecificAndUnkeyedGenericOnly() {
        val e = engine("##.ad-banner", "##a[href*=\"ads.\"]", "cno.to##.cno-ad", "other.com##.other-ad", "~cno.to##[data-ad]")
        val css = e.cosmeticCss("www.cno.to")
        assertTrue(css.contains(".cno-ad"))
        assertTrue(css.contains("a[href*=\"ads.\"]"))
        assertFalse(css.contains(".ad-banner")) // keyed generic rules wait for the page's classes
        assertFalse(css.contains(".other-ad"))
        assertFalse(css.contains("[data-ad]"))
        assertTrue(css.contains("{display:none!important}"))
    }

    @Test fun cosmetic_keyedGenericComeFromPageTokens() {
        val e = engine("##.ad-banner", "##div#sponsor > span", "~cno.to##.not-on-cno", "##.unused")
        assertEquals(listOf(".ad-banner", "div#sponsor > span"),
            e.genericSelectorsFor("www.cno.to", listOf(".ad-banner", "#sponsor", ".not-on-cno", ".nothing")))
        assertEquals(listOf(".not-on-cno"), e.genericSelectorsFor("x.com", listOf(".not-on-cno")))
    }

    @Test fun selectorKey_findsAPlainClassOrId() {
        assertEquals(".ad", FilterEngine.selectorKey(".ad"))
        assertEquals("#top-ad", FilterEngine.selectorKey("div#top-ad > .x"))
        assertEquals(".b", FilterEngine.selectorKey("a[href=\".x\"] .b"))
        assertEquals(".c", FilterEngine.selectorKey("div:not(.a) .c"))
        assertEquals(null, FilterEngine.selectorKey("[id^=\"div-gpt-ad\"]"))
        assertEquals(null, FilterEngine.selectorKey(".a, .b"))
        assertEquals(null, FilterEngine.selectorKey(".a\\:b"))
    }

    @Test fun cosmetic_chunksOf500() {
        val e = FilterEngine.build(listOf((1..1200).map { "x.com##.ad$it" }.asSequence()))
        assertEquals(3, e.cosmeticCss("x.com").split("{display:none!important}").count { it.isNotBlank() })
    }

    @Test fun empty_blocksNothing() {
        assertFalse(FilterEngine.EMPTY.shouldBlock("https://ads.example/", page, ResourceType.SCRIPT))
        assertEquals("", FilterEngine.EMPTY.cosmeticCss("x.com"))
    }
}
