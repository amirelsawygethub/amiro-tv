package tv.amiro.app.browser

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.core.browser.BackAction
import tv.amiro.core.browser.decideBack
import tv.amiro.core.library.isInMyList
import tv.amiro.core.library.recordWatch
import tv.amiro.core.library.toggleMyList
import tv.amiro.core.library.upsertSite
import tv.amiro.core.model.AppState
import tv.amiro.core.model.NavMode
import tv.amiro.core.model.Site
import tv.amiro.core.model.WatchEntry
import tv.amiro.core.net.hostOf
import tv.amiro.core.net.isSameSite
import kotlin.math.roundToInt

private const val MENU_DOUBLE_PRESS_MS = 600L
private const val SEEK_SECONDS = 10

@Composable
fun BrowserScreen(
    site: Site,
    startUrl: String,
    state: AppState,
    update: ((AppState) -> AppState) -> Unit,
    onLeave: () -> Unit,
    onSession: (BrowserSession) -> Unit = {},
) {
    val session = remember(site.id, startUrl) { BrowserSession(site, FilterProvider::current).also(onSession) }
    val generation by session.rendererGeneration.collectAsState()
    val error by session.error.collectAsState()
    val meta by session.meta.collectAsState()
    val blockedCount by session.blockedCount.collectAsState()
    val blockedJump by session.blockedJump.collectAsState()
    val toast by session.jumpToast.collectAsState()
    val pseudoFull by session.pseudoFullscreen.collectAsState()
    val navMode by session.navMode.collectAsState()
    val loading by session.loading.collectAsState()

    var webView by remember { mutableStateOf<AmiroWebView?>(null) }
    var customView by remember { mutableStateOf<Pair<View, WebChromeClient.CustomViewCallback>?>(null) }
    var topBar by remember { mutableStateOf(false) }
    var lastMenuUp by remember { mutableStateOf(0L) }
    var fullscreenSince by remember { mutableStateOf(0L) }
    var fullscreenAccumulated by remember { mutableStateOf(0L) }
    val cursorX = remember { mutableFloatStateOf(-1f) }
    val cursorY = remember { mutableFloatStateOf(-1f) }
    val currentState by rememberUpdatedState(state)
    val save by rememberUpdatedState(update)

    // Keep the session's site in step with edits (e.g. "Always allow") made while browsing.
    LaunchedEffect(state.sites) { state.sites.firstOrNull { it.id == site.id }?.let { session.site = it } }

    fun recordWatch() {
        val url = session.currentUrl ?: return
        val m = session.meta.value
        val s = session.site
        if (!session.watchTracker.onProgress(url, Double.MAX_VALUE)) return
        save { it.recordWatch(WatchEntry(url, s.id, m.title.ifBlank { s.name }, m.image ?: s.logoUrl, System.currentTimeMillis())) }
    }

    val events = remember {
        object : PageEvents {
            override fun onVideoProgress(playedSeconds: Double) {
                if (playedSeconds >= 10.0) recordWatch()
            }
            override fun onShowFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
                customView = view to callback
                fullscreenSince = System.currentTimeMillis()
            }
            override fun onHideFullscreen() {
                fullscreenAccumulated += System.currentTimeMillis() - fullscreenSince
                if (fullscreenAccumulated >= 10_000) recordWatch()
                customView = null
            }
        }
    }

    // Save the site's icon the first time we see it, so its home tile gets real artwork.
    LaunchedEffect(meta.icon) {
        val icon = meta.icon ?: return@LaunchedEffect
        val s = currentState.sites.firstOrNull { it.id == site.id } ?: return@LaunchedEffect
        val pageHost = hostOf(session.currentUrl ?: "") ?: return@LaunchedEffect
        val siteHost = hostOf(s.url) ?: return@LaunchedEffect
        if (s.logoUrl == null && isSameSite(pageHost, siteHost)) update { it.upsertSite(s.copy(logoUrl = icon)) }
    }

    // Fullscreen watched time also counts (players inside other sites' frames can't report progress).
    LaunchedEffect(customView) {
        while (customView != null) {
            delay(1000)
            if (System.currentTimeMillis() - fullscreenSince + fullscreenAccumulated >= 10_000) recordWatch()
        }
    }

    LaunchedEffect(toast) { if (toast != null) { delay(5000); session.clearToast() } }

    // Functions, not values: the remote-key handler is created once and must always see the live state.
    fun isFullscreen() = customView != null || pseudoFull
    fun overlayShown() = topBar || error != null
    val leave by rememberUpdatedState(onLeave)

    fun focusPage() { (customView?.first ?: webView)?.requestFocus() }

    fun handleBack() {
        val wv = webView
        if (error != null) {
            session.clearError()
            if (wv != null && wv.canGoBack()) wv.goBack() else leave()
            return
        }
        when (decideBack(isFullscreen(), overlayShown(), wv?.canGoBack() == true)) {
            BackAction.EXIT_FULLSCREEN -> {
                customView?.second?.onCustomViewHidden()
                wv?.js("window.__amiro && __amiro.exitFull()")
            }
            BackAction.HIDE_OVERLAY -> { topBar = false; focusPage() }
            BackAction.GO_BACK -> wv?.goBack()
            BackAction.LEAVE -> leave()
        }
    }

    fun moveCursor(dx: Float, dy: Float) {
        val wv = webView ?: return
        val w = wv.width.toFloat()
        val h = wv.height.toFloat()
        if (cursorX.floatValue < 0) { cursorX.floatValue = w / 2; cursorY.floatValue = h / 2 }
        val nx = cursorX.floatValue + dx
        val ny = cursorY.floatValue + dy
        val edge = 8f
        if (ny < edge) wv.js("window.scrollBy(0,-240)")
        if (ny > h - edge) wv.js("window.scrollBy(0,240)")
        if (nx < edge) wv.js("window.scrollBy(-240,0)")
        if (nx > w - edge) wv.js("window.scrollBy(240,0)")
        cursorX.floatValue = nx.coerceIn(0f, w - 1)
        cursorY.floatValue = ny.coerceIn(0f, h - 1)
    }

    val interceptor = remember {
        KeyRouter.Interceptor { e ->
            val wv = webView ?: return@Interceptor false
            val down = e.action == KeyEvent.ACTION_DOWN
            val up = e.action == KeyEvent.ACTION_UP
            when (e.keyCode) {
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> { if (up) handleBack(); true }
                KeyEvent.KEYCODE_MENU -> {
                    if (up) {
                        val now = System.currentTimeMillis()
                        if (now - lastMenuUp < MENU_DOUBLE_PRESS_MS) { topBar = !topBar; session.toggleNavMode() } else topBar = !topBar
                        lastMenuUp = now
                        if (!topBar) focusPage()
                    }
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    if (down) wv.js("window.__amiro && __amiro.togglePlay()"); true
                }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (down) wv.js("window.__amiro && __amiro.seek($SEEK_SECONDS)"); true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { if (down) wv.js("window.__amiro && __amiro.seek(-$SEEK_SECONDS)"); true }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (overlayShown()) return@Interceptor false // Compose buttons have focus
                    if (isFullscreen()) {
                        if (down) when (e.keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT -> wv.js("window.__amiro && __amiro.seek(-$SEEK_SECONDS)")
                            KeyEvent.KEYCODE_DPAD_RIGHT -> wv.js("window.__amiro && __amiro.seek($SEEK_SECONDS)")
                            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                                if (e.repeatCount == 0) wv.js("window.__amiro && __amiro.togglePlay()")
                        }
                        return@Interceptor true
                    }
                    val isCenter = e.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || e.keyCode == KeyEvent.KEYCODE_ENTER || e.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                    if (session.navMode.value == NavMode.POINTER) {
                        if (isCenter) { if (up) wv.tapAt(cursorX.floatValue.coerceAtLeast(0f), cursorY.floatValue.coerceAtLeast(0f)) }
                        else if (down) {
                            val step = if (e.repeatCount > 2) 72f else 24f
                            when (e.keyCode) {
                                KeyEvent.KEYCODE_DPAD_UP -> moveCursor(0f, -step)
                                KeyEvent.KEYCODE_DPAD_DOWN -> moveCursor(0f, step)
                                KeyEvent.KEYCODE_DPAD_LEFT -> moveCursor(-step, 0f)
                                KeyEvent.KEYCODE_DPAD_RIGHT -> moveCursor(step, 0f)
                            }
                        }
                        return@Interceptor true
                    }
                    if (isCenter) {
                        if (up) wv.js("window.__amiro ? JSON.stringify(__amiro.clickPoint()) : null") { r ->
                            val p = parsePoint(r)
                            if (p != null) wv.tapAt(p.first, p.second)
                        }
                    } else if (down) {
                        val dir = when (e.keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> "up"; KeyEvent.KEYCODE_DPAD_DOWN -> "down"
                            KeyEvent.KEYCODE_DPAD_LEFT -> "left"; else -> "right"
                        }
                        wv.js("window.__amiro ? __amiro.move('$dir') : false") { r ->
                            if (r != "true" && dir == "up") topBar = true
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    DisposableEffect(interceptor) {
        KeyRouter.interceptor = interceptor
        onDispose { if (KeyRouter.interceptor === interceptor) KeyRouter.interceptor = null }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, webView) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_PAUSE -> webView?.onPause()
                Lifecycle.Event.ON_RESUME -> webView?.onResume()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        key(generation) {
            AndroidView(
                modifier = Modifier.fillMaxSize().testTag("browser:webview"),
                factory = { ctx ->
                    AmiroWebView(ctx, session, events).also { wv ->
                        webView = wv
                        wv.loadUrl(session.currentUrl ?: startUrl)
                        wv.requestFocus()
                    }
                },
                onRelease = { wv ->
                    if (webView === wv) webView = null
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.destroy()
                },
            )
        }

        customView?.let { (view, _) ->
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        (view.parent as? ViewGroup)?.removeView(view)
                        addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                        view.isFocusable = true
                        post { view.requestFocus() }
                    }
                },
            )
        }

        if (navMode == NavMode.POINTER && !isFullscreen() && !overlayShown() && cursorX.floatValue >= 0) {
            val d = LocalDensity.current
            Box(
                Modifier
                    .offset { IntOffset(cursorX.floatValue.roundToInt() - 12, cursorY.floatValue.roundToInt() - 12) }
                    .size(with(d) { 24f.toDp() })
                    .background(AmiroColors.Accent.copy(alpha = 0.85f), CircleShape)
                    .testTag("browser:pointer"),
            )
        }
        LaunchedEffect(navMode) {
            if (navMode == NavMode.POINTER && cursorX.floatValue < 0) moveCursor(0f, 0f)
        }

        if (loading && !isFullscreen()) {
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(3.dp).background(AmiroColors.Accent).testTag("browser:loading"))
        }

        if (topBar && error == null) {
            BrowserTopBar(
                host = hostOf(session.currentUrl ?: startUrl) ?: "",
                blockedCount = blockedCount,
                inMyList = session.currentUrl?.let { state.isInMyList(it) } == true,
                navMode = navMode,
                blockedJumpHost = blockedJump?.let(::hostOf),
                onHome = onLeave,
                onToggleMyList = {
                    val url = session.currentUrl
                    if (url != null) {
                        val m = session.meta.value
                        update { it.toggleMyList(WatchEntry(url, site.id, m.title.ifBlank { site.name }, m.image ?: session.site.logoUrl, System.currentTimeMillis())) }
                    }
                },
                onToggleNav = { session.toggleNavMode(); topBar = false; focusPage() },
                onReload = { webView?.reload(); topBar = false; focusPage() },
                onAllowOnce = { session.allowBlockedJumpOnce()?.let { webView?.loadUrl(it) }; topBar = false; focusPage() },
                onAllowAlways = {
                    session.allowBlockedJumpAlways()?.let { (s, url) -> update { it.upsertSite(s) }; webView?.loadUrl(url) }
                    topBar = false; focusPage()
                },
            )
        }

        toast?.let { host ->
            if (!topBar) {
                Text(
                    "Blocked a jump to $host  ·  press Menu to allow",
                    color = AmiroColors.TextPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(32.dp)
                        .background(AmiroColors.Surface.copy(alpha = 0.92f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .testTag("browser:jump-toast"),
                )
            }
        }

        error?.let { e ->
            ErrorPanel(e, onRetry = { session.clearError(); webView?.loadUrl(e.url); focusPage() }, onHome = onLeave)
        }
    }
}

private fun parsePoint(json: String?): Pair<Float, Float>? {
    if (json == null || json == "null") return null
    // evaluateJavascript returns the stringified JSON as a JS string literal.
    val s = json.trim('"').replace("\\\"", "\"")
    val x = Regex("\"x\":(-?[0-9.]+)").find(s)?.groupValues?.get(1)?.toFloatOrNull() ?: return null
    val y = Regex("\"y\":(-?[0-9.]+)").find(s)?.groupValues?.get(1)?.toFloatOrNull() ?: return null
    return x to y
}

@Composable
private fun BrowserTopBar(
    host: String,
    blockedCount: Int,
    inMyList: Boolean,
    navMode: NavMode,
    blockedJumpHost: String?,
    onHome: () -> Unit,
    onToggleMyList: () -> Unit,
    onToggleNav: () -> Unit,
    onReload: () -> Unit,
    onAllowOnce: () -> Unit,
    onAllowAlways: () -> Unit,
) {
    val first = remember { FocusRequester() }
    Column(
        Modifier
            .fillMaxWidth()
            .background(AmiroColors.Background.copy(alpha = 0.94f))
            .padding(horizontal = 32.dp, vertical = 16.dp)
            .testTag("browser:topbar"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onHome, modifier = Modifier.focusRequester(first).testTag("browser:home")) { Text("‹ Home") }
            Text(host, color = AmiroColors.TextSecondary, modifier = Modifier.widthIn(max = 360.dp), maxLines = 1)
            OutlinedButton(onClick = onToggleMyList, modifier = Modifier.testTag("browser:mylist")) { Text(if (inMyList) "✓ In My List" else "+ My List") }
            OutlinedButton(onClick = onToggleNav, modifier = Modifier.testTag("browser:navmode")) { Text(if (navMode == NavMode.LINKS) "Use pointer" else "Use link jumping") }
            OutlinedButton(onClick = onReload) { Text("Reload") }
            Text("Blocked: $blockedCount", color = AmiroColors.Accent, modifier = Modifier.testTag("browser:blocked"))
        }
        if (blockedJumpHost != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Blocked a jump to $blockedJumpHost", color = AmiroColors.TextPrimary)
                OutlinedButton(onClick = onAllowOnce, modifier = Modifier.testTag("browser:allow-once")) { Text("Allow once") }
                OutlinedButton(onClick = onAllowAlways, modifier = Modifier.testTag("browser:allow-always")) { Text("Always allow") }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

@Composable
private fun ErrorPanel(e: ErrorInfo, onRetry: () -> Unit, onHome: () -> Unit) {
    val retry = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(AmiroColors.Background).testTag("browser:error"), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(e.title, style = MaterialTheme.typography.headlineMedium, color = AmiroColors.TextPrimary)
            Text(e.detail, style = MaterialTheme.typography.bodyLarge, color = AmiroColors.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onRetry, modifier = Modifier.focusRequester(retry).testTag("browser:retry")) { Text("Retry") }
                OutlinedButton(onClick = onHome, modifier = Modifier.testTag("browser:error-home")) { Text("Home") }
            }
        }
    }
    LaunchedEffect(e) { runCatching { retry.requestFocus() } }
}
