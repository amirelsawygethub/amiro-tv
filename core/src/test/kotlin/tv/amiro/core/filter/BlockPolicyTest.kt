package tv.amiro.core.filter

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.amiro.core.model.BlockLevel
import tv.amiro.core.model.Site

class BlockPolicyTest {
    private fun e(vararg l: String) = FilterEngine.build(listOf(l.asSequence()))
    private val filters = FilterSet(
        standard = e("||standard-ad.net^", "||popup-net.com^"),
        strictExtra = e("||cookie-banner.net^"),
        relaxed = e("||popup-net.com^"),
    )
    private fun site(level: BlockLevel) = Site("cno", "cno.to", "https://cno.to/", blockLevel = level)
    private val page = "https://cno.to/"

    @Test fun standard_usesStandardOnly() {
        assertTrue(shouldBlockRequest(filters, site(BlockLevel.STANDARD), "https://standard-ad.net/a.js", page, ResourceType.SCRIPT))
        assertFalse(shouldBlockRequest(filters, site(BlockLevel.STANDARD), "https://cookie-banner.net/a.js", page, ResourceType.SCRIPT))
    }

    @Test fun strict_addsStrictExtra() {
        assertTrue(shouldBlockRequest(filters, site(BlockLevel.STRICT), "https://standard-ad.net/a.js", page, ResourceType.SCRIPT))
        assertTrue(shouldBlockRequest(filters, site(BlockLevel.STRICT), "https://cookie-banner.net/a.js", page, ResourceType.SCRIPT))
    }

    @Test fun relaxed_usesPopupListOnly() {
        assertFalse(shouldBlockRequest(filters, site(BlockLevel.RELAXED), "https://standard-ad.net/a.js", page, ResourceType.SCRIPT))
        assertTrue(shouldBlockRequest(filters, site(BlockLevel.RELAXED), "https://popup-net.com/a.js", page, ResourceType.SCRIPT))
    }
}
