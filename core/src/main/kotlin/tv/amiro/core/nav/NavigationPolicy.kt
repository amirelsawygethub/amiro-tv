package tv.amiro.core.nav

import tv.amiro.core.model.Site
import tv.amiro.core.net.hostOf
import tv.amiro.core.net.isSameSite
import tv.amiro.core.net.registrableDomain

enum class NavDecision { ALLOW, BLOCK_REDIRECT }

/**
 * Decides whether the main page may move to [targetUrl]. Anything that leaves the site (or the site the
 * user is currently on) is held back so ad redirects cannot hijack the screen; the user can allow it.
 *
 * Two cases always pass: a server redirect during the very first load (a site that moved to a new
 * domain), and a link the user deliberately chose with the remote ([userChoseTarget]).
 */
fun decideTopLevelNavigation(
    site: Site,
    currentUrl: String?,
    targetUrl: String,
    isRedirect: Boolean,
    userChoseTarget: Boolean = false,
): NavDecision {
    if (targetUrl.trim().equals("about:blank", ignoreCase = true)) return NavDecision.ALLOW
    val target = hostOf(targetUrl) ?: return NavDecision.BLOCK_REDIRECT
    if (userChoseTarget) return NavDecision.ALLOW
    if (currentUrl == null && isRedirect) return NavDecision.ALLOW
    val siteHost = hostOf(site.url)
    if (siteHost != null && isSameSite(target, siteHost)) return NavDecision.ALLOW
    val current = currentUrl?.let(::hostOf)
    if (current != null && isSameSite(target, current)) return NavDecision.ALLOW
    if (registrableDomain(target) in site.trustedHosts) return NavDecision.ALLOW
    return NavDecision.BLOCK_REDIRECT
}
