package tv.amiro.core.nav

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.amiro.core.model.Site
import tv.amiro.core.nav.NavDecision.ALLOW
import tv.amiro.core.nav.NavDecision.BLOCK_REDIRECT

class NavigationPolicyTest {
    private val cno = Site("cno", "cno.to", "https://cno.to/")
    private val ok = Site("okru", "ok.ru", "https://ok.ru/video")

    @Test fun sameSiteAsSite_allowed() = assertEquals(ALLOW, decideTopLevelNavigation(cno, "https://cno.to/a", "https://www.cno.to/b", isRedirect = false))
    @Test fun okMobileSubdomain_allowed() = assertEquals(ALLOW, decideTopLevelNavigation(ok, "https://ok.ru/video", "https://m.ok.ru/", isRedirect = true))
    @Test fun sameSiteAsCurrentPage_allowed() = assertEquals(ALLOW, decideTopLevelNavigation(cno, "https://mirror.net/x", "https://mirror.net/y", isRedirect = false))
    @Test fun trustedHost_allowed() = assertEquals(ALLOW, decideTopLevelNavigation(cno.copy(trustedHosts = setOf("player.net")), "https://cno.to/", "https://www.player.net/e/1", isRedirect = false))
    @Test fun aboutBlank_allowed() = assertEquals(ALLOW, decideTopLevelNavigation(cno, "https://cno.to/", "about:blank", isRedirect = false))
    @Test fun otherSite_blocked() = assertEquals(BLOCK_REDIRECT, decideTopLevelNavigation(cno, "https://cno.to/", "https://ads.net/landing", isRedirect = false))
    @Test fun otherSiteRedirect_blocked() = assertEquals(BLOCK_REDIRECT, decideTopLevelNavigation(cno, "https://cno.to/", "https://ads.net/landing", isRedirect = true))
    @Test fun intentScheme_blocked() = assertEquals(BLOCK_REDIRECT, decideTopLevelNavigation(cno, "https://cno.to/", "intent://scan/#Intent;scheme=zxing;end", isRedirect = false))
    @Test fun marketScheme_blocked() = assertEquals(BLOCK_REDIRECT, decideTopLevelNavigation(cno, "https://cno.to/", "market://details?id=x", isRedirect = false))
    @Test fun noCurrentPage_usesSite() = assertEquals(ALLOW, decideTopLevelNavigation(cno, null, "https://cno.to/x", isRedirect = false))

    @Test fun firstLoadServerRedirect_toNewDomain_allowed() =
        assertEquals(ALLOW, decideTopLevelNavigation(cno, null, "https://cno-mirror.net/", isRedirect = true))
    @Test fun firstLoadNonRedirectJump_stillBlocked() =
        assertEquals(BLOCK_REDIRECT, decideTopLevelNavigation(cno, null, "https://ads.net/", isRedirect = false))
    @Test fun userChosenLink_toOtherSite_allowed() =
        assertEquals(ALLOW, decideTopLevelNavigation(cno, "https://cno.to/x", "https://server2.net/e/1", isRedirect = false, userChoseTarget = true))
    @Test fun userChosenLink_doesNotAllowOtherSchemes() =
        assertEquals(BLOCK_REDIRECT, decideTopLevelNavigation(cno, "https://cno.to/x", "intent://x#Intent;end", isRedirect = false, userChoseTarget = true))
}
