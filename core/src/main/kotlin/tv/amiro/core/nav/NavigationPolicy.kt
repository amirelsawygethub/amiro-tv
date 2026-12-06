package tv.amiro.core.nav

import tv.amiro.core.model.Site
import tv.amiro.core.net.hostOf
import tv.amiro.core.net.isSameSite
import tv.amiro.core.net.registrableDomain

enum class NavDecision { ALLOW, BLOCK_REDIRECT }

/**
 * Decides whether a top-level (main frame) navigation may proceed. Anything that leaves the site you chose,
 * whether by click or script, is blocked unless you trusted that site; non-web schemes are always blocked.
 */
@Suppress("UNUSED_PARAMETER")
fun decideTopLevelNavigation(site: Site, currentUrl: String?, targetUrl: String, isRedirect: Boolean): NavDecision {
    val target = targetUrl.trim()
    if (target.equals("about:blank", ignoreCase = true)) return NavDecision.ALLOW
    val scheme = target.substringBefore(':', "").lowercase()
    if (scheme != "http" && scheme != "https") return NavDecision.BLOCK_REDIRECT
    val targetHost = hostOf(target) ?: return NavDecision.BLOCK_REDIRECT
    val siteHost = hostOf(site.url)
    if (siteHost != null && isSameSite(targetHost, siteHost)) return NavDecision.ALLOW
    val currentHost = currentUrl?.let { hostOf(it) }
    if (currentHost != null && isSameSite(targetHost, currentHost)) return NavDecision.ALLOW
    val targetDomain = registrableDomain(targetHost)
    if (site.trustedHosts.any { registrableDomain(it) == targetDomain }) return NavDecision.ALLOW
    return NavDecision.BLOCK_REDIRECT
}
