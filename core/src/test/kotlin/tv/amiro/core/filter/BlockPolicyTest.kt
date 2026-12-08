package tv.amiro.core.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.amiro.core.model.BlockLevel
import tv.amiro.core.model.Site

class BlockPolicyTest {
    private fun e(vararg l: String) = FilterEngine.build(listOf(l.asSequence()))
    private val filters = FilterSet(standard = e("||ads.example^"), strictExtra = e("||cookie.example^"), relaxed = e("||pop.example^"))
    private fun site(level: BlockLevel) = Site("s", "S", "https://cno.to/", blockLevel = level)
    private val page = "https://cno.to/"

    @Test fun standard_usesStandardOnly() {
        assertTrue(shouldBlockRequest(filters, site(BlockLevel.STANDARD), "https://ads.example/a", page, ResourceType.SCRIPT))
        assertFalse(shouldBlockRequest(filters, site(BlockLevel.STANDARD), "https://cookie.example/a", page, ResourceType.SCRIPT))
    }

    @Test fun strict_addsStrictExtra() {
        assertTrue(shouldBlockRequest(filters, site(BlockLevel.STRICT), "https://ads.example/a", page, ResourceType.SCRIPT))
        assertTrue(shouldBlockRequest(filters, site(BlockLevel.STRICT), "https://cookie.example/a", page, ResourceType.SCRIPT))
    }

    @Test fun relaxed_usesOnlyPopupList() {
        assertFalse(shouldBlockRequest(filters, site(BlockLevel.RELAXED), "https://ads.example/a", page, ResourceType.SCRIPT))
        assertTrue(shouldBlockRequest(filters, site(BlockLevel.RELAXED), "https://pop.example/a", page, ResourceType.SCRIPT))
    }

    @Test fun standardAndStrict_alsoApplyPopupList() {
        assertTrue(shouldBlockRequest(filters, site(BlockLevel.STANDARD), "https://pop.example/a", page, ResourceType.SCRIPT))
    }

    @Test fun cosmetic_relaxedHasNone_strictHasMore() {
        val f = FilterSet(e("cno.to##.std", "##.gstd"), e("cno.to##.strict", "##.gstrict"), e("cno.to##.relaxed"))
        val host = "cno.to"
        val tokens = listOf(".gstd", ".gstrict")
        assertTrue(cosmeticCssFor(f, site(BlockLevel.STANDARD), host).contains(".std"))
        assertFalse(cosmeticCssFor(f, site(BlockLevel.STANDARD), host).contains(".strict"))
        assertTrue(cosmeticCssFor(f, site(BlockLevel.STRICT), host).contains(".strict"))
        assertFalse(cosmeticCssFor(f, site(BlockLevel.RELAXED), host).contains(".std"))
        assertEquals(listOf(".gstd"), genericSelectorsFor(f, site(BlockLevel.STANDARD), host, tokens))
        assertEquals(listOf(".gstd", ".gstrict"), genericSelectorsFor(f, site(BlockLevel.STRICT), host, tokens))
        assertEquals(emptyList<String>(), genericSelectorsFor(f, site(BlockLevel.RELAXED), host, tokens))
    }
}
