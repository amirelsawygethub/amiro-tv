package tv.amiro.app.browser

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import tv.amiro.core.browser.WatchTracker
import tv.amiro.core.filter.FilterSet
import tv.amiro.core.filter.ResourceType
import tv.amiro.core.filter.shouldBlockRequest
import tv.amiro.core.model.NavMode
import tv.amiro.core.model.Site
import tv.amiro.core.nav.NavDecision
import tv.amiro.core.nav.decideTopLevelNavigation
import tv.amiro.core.net.hostOf
import tv.amiro.core.net.registrableDomain

data class ErrorInfo(val title: String, val detail: String, val url: String)

/** What the page told us about itself (for Continue Watching, My List and site tiles). */
data class PageMeta(val title: String = "", val image: String? = null, val icon: String? = null)

/**
 * Everything one browser screen knows, shared between WebView callbacks (any thread) and Compose.
 * Contains no Android types so its rules stay easy to follow.
 */
class BrowserSession(
    initialSite: Site,
    private val filters: () -> FilterSet,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Volatile var site: Site = initialSite
    @Volatile var currentUrl: String? = null
        private set

    private val tempAllowed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    val watchTracker = WatchTracker()

    private val _blocked = MutableStateFlow(0)
    val blockedCount: StateFlow<Int> = _blocked.asStateFlow()

    private val _blockedJump = MutableStateFlow<String?>(null)
    /** Last cross-site jump we stopped; the top bar offers to allow it. */
    val blockedJump: StateFlow<String?> = _blockedJump.asStateFlow()

    private val _jumpToast = MutableStateFlow<String?>(null)
    val jumpToast: StateFlow<String?> = _jumpToast.asStateFlow()

    private val _error = MutableStateFlow<ErrorInfo?>(null)
    val error: StateFlow<ErrorInfo?> = _error.asStateFlow()

    private val _meta = MutableStateFlow(PageMeta())
    val meta: StateFlow<PageMeta> = _meta.asStateFlow()

    private val _pseudoFull = MutableStateFlow(false)
    val pseudoFullscreen: StateFlow<Boolean> = _pseudoFull.asStateFlow()

    private val _navMode = MutableStateFlow(initialSite.navMode)
    val navMode: StateFlow<NavMode> = _navMode.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _rendererGeneration = MutableStateFlow(0)
    val rendererGeneration: StateFlow<Int> = _rendererGeneration.asStateFlow()

    fun shouldBlock(url: String, type: ResourceType): Boolean {
        val page = currentUrl ?: site.url
        val blocked = shouldBlockRequest(filters(), site, url, page, type)
        if (blocked) _blocked.update { it + 1 }
        return blocked
    }

    @Volatile private var tapHref: String? = null
    @Volatile private var tapAt = 0L

    /** The remote just clicked a link pointing at [href]; a matching navigation in the next few seconds is the user's choice. */
    fun onUserTap(href: String?) {
        tapHref = href?.substringBefore('#')
        tapAt = clock()
    }

    @Volatile private var lastTouch = Long.MIN_VALUE / 2

    /** A finger (or the remote's synthetic tap) just touched the page. */
    fun onPageTouch() { lastTouch = clock() }

    /**
     * The page script reports the link under a touch. Page scripts can post this message too, so it only
     * counts right after a real touch on the view.
     */
    fun onPageTapHref(href: String) {
        if (clock() - lastTouch <= TOUCH_REPORT_WINDOW_MS) onUserTap(href)
    }

    private fun userChose(url: String, isRedirect: Boolean, hasGesture: Boolean): Boolean {
        val href = tapHref ?: return false
        if (isRedirect || !hasGesture || clock() - tapAt > TAP_WINDOW_MS) return false
        return url.substringBefore('#') == href
    }

    fun decideNavigation(url: String, isRedirect: Boolean, hasGesture: Boolean = false): NavDecision {
        val effective = if (tempAllowed.isEmpty()) site else site.copy(trustedHosts = site.trustedHosts + tempAllowed)
        val chose = userChose(url, isRedirect, hasGesture)
        if (chose) tapHref = null
        val d = decideTopLevelNavigation(effective, currentUrl, url, isRedirect, userChoseTarget = chose)
        if (d == NavDecision.BLOCK_REDIRECT) {
            _blocked.update { it + 1 }
            if (hostOf(url) != null) {
                _blockedJump.value = url
                _jumpToast.value = hostOf(url)
            }
        }
        return d
    }

    fun popupBlocked() { _blocked.update { it + 1 } }

    /** "Allow once": the jump's site is allowed for the rest of this visit. Returns the URL to load. */
    fun allowBlockedJumpOnce(): String? {
        val url = _blockedJump.value ?: return null
        hostOf(url)?.let { tempAllowed += registrableDomain(it) }
        _blockedJump.value = null
        return url
    }

    /** "Always allow": returns the updated site to save, plus the URL to load. */
    fun allowBlockedJumpAlways(): Pair<Site, String>? {
        val url = _blockedJump.value ?: return null
        val host = hostOf(url) ?: return null
        val updated = site.copy(trustedHosts = site.trustedHosts + registrableDomain(host))
        site = updated
        _blockedJump.value = null
        return updated to url
    }

    fun clearToast() { _jumpToast.value = null }

    fun onPageStarted(url: String) {
        currentUrl = url
        _loading.value = true
        _error.value = null
        _pseudoFull.value = false
        _blocked.value = 0
        _meta.value = PageMeta()
    }

    fun onUrlChanged(url: String) { currentUrl = url }
    fun onPageFinished() { _loading.value = false }
    fun onMainFrameError(e: ErrorInfo) { _error.value = e; _loading.value = false }
    fun clearError() { _error.value = null }
    fun onMeta(m: PageMeta) { _meta.value = m }
    fun onTitle(title: String) { if (_meta.value.title.isBlank()) _meta.update { it.copy(title = title) } }
    fun setPseudoFullscreen(on: Boolean) { _pseudoFull.value = on }
    fun toggleNavMode() { _navMode.update { if (it == NavMode.LINKS) NavMode.POINTER else NavMode.LINKS } }
    @Volatile private var lastRendererDeath = Long.MIN_VALUE / 2

    /**
     * The page's renderer died. A fresh WebView replaces the dead one; if this keeps happening the page is
     * not reloaded again automatically (that would loop forever) and the error panel offers Retry instead.
     */
    fun onRendererGone() {
        val now = clock()
        val repeated = now - lastRendererDeath < CRASH_LOOP_WINDOW_MS
        lastRendererDeath = now
        _pseudoFull.value = false
        if (repeated) {
            _error.value = ErrorInfo(
                "This page keeps crashing",
                "The TV's web engine stopped twice on this page. Try again, or go back Home.",
                currentUrl ?: site.url,
            )
            _loading.value = false
        }
        _rendererGeneration.update { it + 1 }
    }

    private companion object {
        const val TAP_WINDOW_MS = 5_000L
        const val TOUCH_REPORT_WINDOW_MS = 1_500L
        const val CRASH_LOOP_WINDOW_MS = 60_000L
    }
}
