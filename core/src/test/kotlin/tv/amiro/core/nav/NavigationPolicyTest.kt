package tv.amiro.core.nav

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.amiro.core.model.Site

class NavigationPolicyTest {
    private val cno = Site("cno", "cno.to", "https://cno.to/")
    private val okru = Site("okru", "ok.ru", "https://ok.ru/video")

    @Test fun sameSiteAsSite_allowed() =
        assertEquals(NavDecision.ALLOW, decideTopLevelNavigation(cno, "https://cno.to/", "https://www.cno.to/movie/1", isRedirect = false))

    @Test fun mobileSubdomain_allowed() =
        assertEquals(NavDecision.ALLOW, decideTopLevelNavigation(okru, "https://ok.ru/video", "https://m.ok.ru/", isRedirect = true))

    @Test fun sameSiteAsCurrentPage_allowed() =
        assertEquals(NavDecision.ALLOW, decideTopLevelNavigation(cno, "https://player.net/embed/1", "https://player.net/embed/2", isRedirect = false))

    @Test fun trustedHost_allowed() =
        assertEquals(NavDecision.ALLOW, decideTopLevelNavigation(cno.copy(trustedHosts = setOf("player.net")), "https://cno.to/", "https://cdn.player.net/x", isRedirect = true))

    @Test fun aboutBlank_allowed() =
        assertEquals(NavDecision.ALLOW, decideTopLevelNavigation(cno, "https://cno.to/", "about:blank", isRedirect = false))

    @Test fun otherSite_scriptRedirect_blocked() =
        assertEquals(NavDecision.BLOCK_REDIRECT, decideTopLevelNavigation(cno, "https://cno.to/", "https://ads.net/landing", isRedirect = true))

    @Test fun otherSite_userClick_blocked() =
        assertEquals(NavDecision.BLOCK_REDIRECT, decideTopLevelNavigation(cno, "https://cno.to/", "https://ads.net/landing", isRedirect = false))

    @Test fun intentScheme_blocked() =
        assertEquals(NavDecision.BLOCK_REDIRECT, decideTopLevelNavigation(cno, "https://cno.to/", "intent://scan/#Intent;scheme=zxing;end", isRedirect = false))

    @Test fun marketAndTel_blocked() {
        assertEquals(NavDecision.BLOCK_REDIRECT, decideTopLevelNavigation(cno, null, "market://details?id=x", isRedirect = false))
        assertEquals(NavDecision.BLOCK_REDIRECT, decideTopLevelNavigation(cno, null, "tel:123", isRedirect = false))
    }

    @Test fun firstLoadOfSiteUrl_allowed() =
        assertEquals(NavDecision.ALLOW, decideTopLevelNavigation(cno, null, "https://cno.to/", isRedirect = false))
}
