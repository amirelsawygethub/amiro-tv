package tv.amiro.app.ui.browser

import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Text
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import tv.amiro.app.browser.BrowserController
import tv.amiro.app.browser.BrowserState
import tv.amiro.app.browser.BrowserTestHook
import tv.amiro.app.browser.ErrorPanel
import tv.amiro.app.browser.TopBar
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.app.ui.theme.Background
import tv.amiro.app.ui.theme.Surface
import tv.amiro.core.library.isInMyList
import tv.amiro.core.library.toggleMyList
import tv.amiro.core.library.upsertSite
import tv.amiro.core.model.AppState
import tv.amiro.core.model.Site
import tv.amiro.core.model.WatchEntry
import tv.amiro.core.net.hostOf
import tv.amiro.core.net.registrableDomain

/** Full-screen site browser. Back: leave fullscreen, hide bar, previous page, then Home. */
@Composable
fun BrowserScreen(
    screen: Screen.Browser,
    state: AppState,
    nav: Navigator,
    onUpdate: ((AppState) -> AppState) -> Unit,
    configure: (BrowserController) -> Unit = {},
) {
    val context = LocalContext.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val site = state.sites.firstOrNull { it.id == screen.siteId }
        ?: Site(screen.siteId, hostOf(screen.url) ?: screen.url, screen.url)
    val controller = remember(screen.siteId) {
        BrowserController(context, site, BrowserState()).also {
            configure(it)
            it.load(screen.url)
        }
    }
    LaunchedEffect(site) { controller.site = site }
    DisposableEffect(controller) {
        BrowserTestHook.current = controller
        onDispose { controller.destroy() }
    }

    val bs = controller.state
    val generation by bs.webViewGeneration.collectAsState()
    val fullscreen by bs.isFullscreen.collectAsState()
    val error by bs.error.collectAsState()
    val blocked by bs.blockedCount.collectAsState()
    val redirectHost by bs.blockedRedirect.collectAsState()
    val currentUrl by bs.currentUrl.collectAsState()
    val title by bs.pageTitle.collectAsState()
    val image by bs.pageImage.collectAsState()
    val pointer by bs.pointerMode.collectAsState()
    var barVisible by remember { mutableStateOf(false) }
    val backFocus = remember { FocusRequester() }

    fun focusPage() {
        val target = controller.customView ?: controller.webView
        target.requestFocus()
    }

    BackHandler {
        when {
            fullscreen -> controller.exitFullscreen()
            barVisible -> { barVisible = false; focusPage() }
            error == null && controller.canGoBack() -> controller.goBack()
            error != null && controller.canGoBack() -> controller.goBack()
            else -> nav.back()
        }
    }

    // Menu toggles the top bar; handled on the WebView because it owns key focus while browsing.
    LaunchedEffect(controller, generation) {
        controller.webView.setOnKeyListener { _, code, event ->
            when (code) {
                KeyEvent.KEYCODE_MENU -> {
                    if (event.action == KeyEvent.ACTION_UP) barVisible = !barVisible
                    true
                }
                // Route Back to the app's Back order even if the page would swallow it.
                KeyEvent.KEYCODE_BACK -> {
                    if (event.action == KeyEvent.ACTION_UP) backDispatcher?.onBackPressed()
                    true
                }
                else -> false
            }
        }
    }
    LaunchedEffect(barVisible) {
        awaitFrame()
        if (barVisible) runCatching { backFocus.requestFocus() } else focusPage()
    }
    LaunchedEffect(fullscreen) { awaitFrame(); focusPage() }
    LaunchedEffect(redirectHost) {
        if (redirectHost != null) { delay(10_000); if (!barVisible) controller.clearBlockedRedirect() }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        key(generation) {
            AndroidView(
                factory = { controller.webView.also { (it.parent as? ViewGroup)?.removeView(it) } },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (barVisible && !fullscreen && error == null) {
            TopBar(
                host = currentUrl?.let { hostOf(it) } ?: "",
                inMyList = currentUrl?.let { state.isInMyList(it) } ?: false,
                pointerMode = pointer,
                blockedCount = blocked,
                blockedRedirectHost = redirectHost,
                backFocus = backFocus,
                onBack = { nav.back() },
                onToggleMyList = {
                    val url = currentUrl ?: return@TopBar
                    onUpdate { it.toggleMyList(WatchEntry(url, site.id, title.ifBlank { url }, image ?: site.logoUrl, System.currentTimeMillis())) }
                },
                onTogglePointer = { bs.pointerMode.value = !bs.pointerMode.value },
                onAllowOnce = { controller.allowBlockedOnce(); barVisible = false },
                onAlwaysAllow = {
                    val host = redirectHost
                    if (host != null) onUpdate { it.upsertSite(site.copy(trustedHosts = site.trustedHosts + registrableDomain(host))) }
                    controller.allowBlockedOnce()
                    barVisible = false
                },
            )
        }
        if (redirectHost != null && !barVisible && !fullscreen) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(32.dp)
                    .background(Surface, RoundedCornerShape(10.dp))
                    .padding(horizontal = 24.dp, vertical = 14.dp)
                    .testTag("redirect:panel"),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Blocked a jump to $redirectHost. Press Menu to allow it.", color = Color.White, fontSize = 18.sp)
            }
        }
        val err = error
        if (err != null) {
            ErrorPanel(err, onRetry = { controller.retry() }, onHome = { nav.back() })
        }
        if (fullscreen) {
            val view = controller.customView
            if (view != null) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            (view.parent as? ViewGroup)?.removeView(view)
                            addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                        }
                    },
                    modifier = Modifier.fillMaxSize().background(Background),
                )
            }
        }
    }
}
