package tv.amiro.core.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.amiro.core.filter.ResourceType.IMAGE
import tv.amiro.core.filter.ResourceType.SCRIPT

class FilterEngineTest {
    private fun engine(vararg lines: String) = FilterEngine.build(listOf(lines.asSequence()))
    private val page = "https://cno.to/series/1"

    @Test fun hostAnchor_blocksDomainAndSubdomains() {
        val e = engine("||ads.example^")
        assertTrue(e.shouldBlock("https://ads.example/x.js", page, SCRIPT))
        assertTrue(e.shouldBlock("https://sub.ads.example/a", page, SCRIPT))
        assertFalse(e.shouldBlock("https://notads.example/", page, SCRIPT))
        assertFalse(e.shouldBlock("https://ads.example.org/", page, SCRIPT))
    }

    @Test fun hostAnchor_withPath() {
        val e = engine("||cdn.x.com/ads/")
        assertTrue(e.shouldBlock("https://cdn.x.com/ads/1.js", page, SCRIPT))
        assertFalse(e.shouldBlock("https://cdn.x.com/app/1.js", page, SCRIPT))
    }

    @Test fun exception_winsUnlessImportant() {
        assertFalse(engine("||ads.example^", "@@||ads.example/ok^").shouldBlock("https://ads.example/ok", page, SCRIPT))
        assertTrue(engine("||ads.example^\$important", "@@||ads.example/ok^").shouldBlock("https://ads.example/ok", page, SCRIPT))
    }

    @Test fun wildcardSubstring() {
        val e = engine("/banner/*/img^")
        assertTrue(e.shouldBlock("https://x.com/banner/1/img?x", page, IMAGE))
        assertFalse(e.shouldBlock("https://x.com/banner/1/imgs", page, IMAGE))
    }

    @Test fun startAndEndAnchors() {
        val e = engine("|https://track.", ".gif|")
        assertTrue(e.shouldBlock("https://track.io/p", page, IMAGE))
        assertFalse(e.shouldBlock("https://x.com/?u=https://track.io", page, IMAGE))
        assertTrue(e.shouldBlock("https://x.com/pixel.gif", page, IMAGE))
        assertFalse(e.shouldBlock("https://x.com/pixel.gif?x", page, IMAGE))
    }

    @Test fun thirdParty() {
        val e = engine("||tracker.net^\$third-party")
        assertTrue(e.shouldBlock("https://tracker.net/p", "https://cno.to/", SCRIPT))
        assertFalse(e.shouldBlock("https://tracker.net/p", "https://tracker.net/", SCRIPT))
        val first = engine("||tracker.net^\$~third-party")
        assertFalse(first.shouldBlock("https://tracker.net/p", "https://cno.to/", SCRIPT))
        assertTrue(first.shouldBlock("https://tracker.net/p", "https://www.tracker.net/", SCRIPT))
    }

    @Test fun domainOption() {
        val e = engine("/popunder.js\$domain=cno.to|~safe.cno.to")
        assertTrue(e.shouldBlock("https://x.com/popunder.js", "https://cno.to/", SCRIPT))
        assertTrue(e.shouldBlock("https://x.com/popunder.js", "https://www.cno.to/", SCRIPT))
        assertFalse(e.shouldBlock("https://x.com/popunder.js", "https://safe.cno.to/", SCRIPT))
        assertFalse(e.shouldBlock("https://x.com/popunder.js", "https://ok.ru/", SCRIPT))
    }

    @Test fun typeOptions() {
        assertFalse(engine("||ads.example^\$script").shouldBlock("https://ads.example/a.png", page, IMAGE))
        assertTrue(engine("||ads.example^\$script").shouldBlock("https://ads.example/a.js", page, SCRIPT))
        assertTrue(engine("||ads.example^\$~script").shouldBlock("https://ads.example/a.png", page, IMAGE))
        assertFalse(engine("||ads.example^\$~script").shouldBlock("https://ads.example/a.js", page, SCRIPT))
    }

    @Test fun popupOnlyRules_ignoredForRequests() {
        assertFalse(engine("||pop.example^\$popup").shouldBlock("https://pop.example/", page, SCRIPT))
    }

    @Test fun caseInsensitive() {
        assertTrue(engine("||Ads.Example^").shouldBlock("https://ADS.example/X", page, SCRIPT))
    }

    @Test fun malformedAndUnsupported_skippedWithoutThrowing() {
        val e = engine(
            "", "! comment", "[Adblock Plus 2.0]", "||", "$$$", "##", "/regex[0-9]+/", "||x.com^\$redirect=noop.js",
            "example.com##+js(nowebrtc)", "example.com#?#div:has(a)", "example.com#@#.ad", "||x.com^\$csp=script-src 'none'",
            "||y.com^\$removeparam=utm", "||ok.example^",
        )
        assertEquals(1, e.networkRuleCount)
        assertFalse(e.shouldBlock("https://x.com/a", page, SCRIPT))
    }

    @Test fun separatorMatchesEndOfUrl() {
        assertTrue(engine("||ads.example^").shouldBlock("https://ads.example", page, SCRIPT))
    }

    @Test fun cosmetic_genericAndSiteSpecific() {
        val e = engine("##.ad-banner", "cno.to,ok.ru##div[id^=\"pop\"]", "other.com##.only-other", "~cno.to##.not-on-cno")
        val css = e.cosmeticCss("www.cno.to")
        assertTrue(css.contains(".ad-banner"))
        assertTrue(css.contains("div[id^=\"pop\"]"))
        assertFalse(css.contains(".only-other"))
        assertFalse(css.contains(".not-on-cno"))
        assertTrue(css.contains("{display:none!important}"))
    }

    @Test fun cosmetic_chunksOf500() {
        val rules = (1..1200).map { "##.a$it" }.toTypedArray()
        val css = engine(*rules).cosmeticCss("x.com")
        assertEquals(3, Regex("\\{display:none!important\\}").findAll(css).count())
    }

    @Test fun empty_blocksNothing() {
        assertFalse(FilterEngine.EMPTY.shouldBlock("https://ads.example/", page, SCRIPT))
        assertEquals("", FilterEngine.EMPTY.cosmeticCss("cno.to"))
    }

    @Test fun cosmeticException_removesGenericSelectorForThatSite() {
        val e = engine("##.ad-box", "##.promo", "cno.to#@#.ad-box")
        assertFalse(e.cosmeticCss("cno.to").contains(".ad-box"))
        assertTrue(e.cosmeticCss("cno.to").contains(".promo"))
        assertTrue(e.cosmeticCss("ok.ru").contains(".ad-box"))
    }

    @Test fun genericHide_disablesGenericCosmeticsForSite() {
        val e = engine("##.ad-box", "cno.to##.site-ad", "@@||cno.to^\$generichide")
        val css = e.cosmeticCss("www.cno.to")
        assertFalse(css.contains(".ad-box"))
        assertTrue(css.contains(".site-ad"))
        assertTrue(e.cosmeticCss("ok.ru").contains(".ad-box"))
    }
}
