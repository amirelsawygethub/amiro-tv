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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import tv.amiro.app.ui.components.Button
import androidx.tv.material3.MaterialTheme
import tv.amiro.app.ui.components.OutlinedButton
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.core.browser.BackAction
import tv.amiro.core.browser.clampCursor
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
    // A long press on OK opened the top bar; its key-up must not also click.
    var swallowCenterUp by remember { mutableStateOf(false) }
    var fullscreenSince by remember { mutableStateOf(0L) }
    var fullscreenAccumulated by remember { mutableStateOf(0L) }
    val cursorX = remember { mutableFloatStateOf(-1f) }
    val cursorY = remember { mutableFloatStateOf(-1f) }
    val currentState by rememberUpdatedState(state)
    // Tablets and phones have no remote: they get an on-screen menu button instead of "hold OK".
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = remember { context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK) }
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

    // A crashed renderer takes its fullscreen video view with it; never leave the user on a black screen.
    LaunchedEffect(generation) {
        if (generation > 0) {
            customView?.second?.let { cb -> runCatching { cb.onCustomViewHidden() } }
            customView = null
            topBar = false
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
                customView?.let { (_, cb) -> runCatching { cb.onCustomViewHidden() }; events.onHideFullscreen() }
                session.setPseudoFullscreen(false)
                if (wv != null && !wv.rendererGone) wv.js("window.__amiro && __amiro.exitFull()")
                focusPage()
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
        if (w <= 0f || h <= 0f) return // not laid out yet
        if (cursorX.floatValue < 0) { cursorX.floatValue = w / 2; cursorY.floatValue = h / 2 }
        val nx = cursorX.floatValue + dx
        val ny = cursorY.floatValue + dy
        val edge = 8f
        if (ny < edge) wv.js("window.scrollBy(0,-240)")
        if (ny > h - edge) wv.js("window.scrollBy(0,240)")
        if (nx < edge) wv.js("window.scrollBy(-240,0)")
        if (nx > w - edge) wv.js("window.scrollBy(240,0)")
        val (cx, cy) = clampCursor(nx, ny, w, h) ?: return
        cursorX.floatValue = cx
        cursorY.floatValue = cy
        // Frame and name the item under the pointer, so it is clear what OK will press.
        wv.js("window.__amiro && __amiro.hoverAt($cx,$cy)")
    }

    val interceptor = remember {
        KeyRouter.Interceptor { e ->
            val wv = webView ?: return@Interceptor false
            val down = e.action == KeyEvent.ACTION_DOWN
            val up = e.action == KeyEvent.ACTION_UP
            when (e.keyCode) {
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> { if (up) handleBack(); true }
                KeyEvent.KEYCODE_MENU -> {
                    if (error != null) return@Interceptor true // nothing to show over the error panel
                    if (up) {
                        // The pointer/link switch lives in the top bar; a double press toggled it by accident.
                        topBar = !topBar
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
                    val isCenter = e.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || e.keyCode == KeyEvent.KEYCODE_ENTER || e.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                    if (isCenter && up && swallowCenterUp) { swallowCenterUp = false; return@Interceptor true }
                    if (overlayShown()) return@Interceptor false // Compose buttons have focus
                    // Google TV remotes have no Menu key: holding OK opens the top bar instead.
                    if (isCenter && down && e.repeatCount == 1 && !isFullscreen()) {
                        swallowCenterUp = true
                        topBar = true
                        return@Interceptor true
                    }
                    if (isCenter && down && e.repeatCount > 1) return@Interceptor true
                    if (isFullscreen()) {
                        if (down) when (e.keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT -> wv.js("window.__amiro && __amiro.seek(-$SEEK_SECONDS)")
                            KeyEvent.KEYCODE_DPAD_RIGHT -> wv.js("window.__amiro && __amiro.seek($SEEK_SECONDS)")
                            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                                if (e.repeatCount == 0) wv.js("window.__amiro && __amiro.togglePlay()")
                        }
                        return@Interceptor true
                    }
                    if (session.navMode.value == NavMode.POINTER) {
                        if (isCenter) {
                            if (up && cursorX.floatValue >= 0) {
                                val x = cursorX.floatValue
                                val y = cursorY.floatValue
                                wv.js("window.__amiro ? __amiro.hrefAt($x,$y) : null") { r ->
                                    session.onUserTap(parseJsString(r))
                                    wv.tapAt(x, y)
                                }
                            }
                        }
                        else if (down) {
                            // Faster than before, and speeding up the longer a key is held.
                            val step = when {
                                e.repeatCount > 10 -> 140f
                                e.repeatCount > 2 -> 90f
                                else -> 36f
                            }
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
                            if (p != null) {
                                session.onUserTap(p.href)
                                wv.tapAt(p.x, p.y)
                            }
                        }
                    } else if (down) {
                        val dir = when (e.keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> "up"; KeyEvent.KEYCODE_DPAD_DOWN -> "down"
                            KeyEvent.KEYCODE_DPAD_LEFT -> "left"; else -> "right"
                        }
                        wv.move(dir, repeat = e.repeatCount > 0) { moved ->
                            if (!moved && dir == "up") topBar = true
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

    // The page's own fullscreen view (usually video) goes straight onto the app window, above everything,
    // as Android expects. Inside the Compose layout, TVs that draw fullscreen video on a separate video layer
    // showed only black (with sound) until Back.
    val hostView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(customView) {
        val view = customView?.first
        val decor = hostView.rootView as? ViewGroup
        if (view == null || decor == null) return@DisposableEffect onDispose { }
        val holder = FrameLayout(hostView.context).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            (view.parent as? ViewGroup)?.removeView(view)
            addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        decor.addView(holder, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        view.isFocusable = true
        view.post { view.requestFocus() }
        onDispose {
            holder.removeView(view)
            decor.removeView(holder)
            focusPage()
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, webView) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_PAUSE -> {
                    webView?.onPause()
                    android.webkit.CookieManager.getInstance().flush() // keep site logins if the TV kills the app
                }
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
                        // After a crash loop the error panel is showing; Retry loads the page on this fresh view.
                        if (session.error.value == null) wv.loadUrl(session.currentUrl ?: startUrl)
                        wv.requestFocus()
                    }
                },
                onRelease = { wv ->
                    if (webView === wv) webView = null
                    if (!wv.rendererGone) {
                        wv.stopLoading()
                        wv.loadUrl("about:blank")
                    }
                    wv.destroy()
                },
            )
        }

        if (navMode == NavMode.POINTER && !isFullscreen() && !overlayShown() && cursorX.floatValue >= 0) {
            val d = LocalDensity.current
            // A large yellow dot with dark and white rims stands out on light and dark pages alike.
            val sizePx = 40f
            val half = (sizePx / 2).roundToInt()
            Box(
                Modifier
                    .offset { IntOffset(cursorX.floatValue.roundToInt() - half, cursorY.floatValue.roundToInt() - half) }
                    .size(with(d) { sizePx.toDp() })
                    .background(Color.Black.copy(alpha = 0.75f), CircleShape)
                    .padding(with(d) { 3f.toDp() })
                    .background(Color.White, CircleShape)
                    .padding(with(d) { 3f.toDp() })
                    .background(PointerYellow, CircleShape)
                    .testTag("browser:pointer"),
            )
        }
        LaunchedEffect(navMode) {
            webView?.js("window.__amiro && __amiro.clearFocus && __amiro.clearFocus()")
            if (navMode == NavMode.POINTER) moveCursor(0f, 0f)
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
                onClose = { topBar = false; focusPage() },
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
                    if (isTv) "Blocked a jump to $host  ·  hold OK to allow" else "Blocked a jump to $host  ·  tap ☰ to allow",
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

        if (!isTv && !isFullscreen() && error == null) {
            Button(
                onClick = { topBar = !topBar; if (!topBar) focusPage() },
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).testTag("browser:menu"),
            ) { Text(if (topBar) "✕" else "☰") }
        }

        error?.let { e ->
            ErrorPanel(e, onRetry = { session.clearError(); webView?.loadUrl(e.url); focusPage() }, onHome = onLeave)
        }
    }
}

private val PointerYellow = Color(0xFFFFD400)

internal class ClickPoint(val x: Float, val y: Float, val href: String?)

private val pointJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

/** evaluateJavascript returns JSON.stringify output as a JS string literal, so it is decoded twice. */
internal fun parsePoint(raw: String?): ClickPoint? {
    val inner = parseJsString(raw) ?: return null
    val o = runCatching { pointJson.parseToJsonElement(inner) as? kotlinx.serialization.json.JsonObject }.getOrNull() ?: return null
    fun num(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toFloatOrNull()
    val x = num("x") ?: return null
    val y = num("y") ?: return null
    val href = (o["href"] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
    return ClickPoint(x, y, href)
}

/** Decodes a JS string value returned by evaluateJavascript; null for null/undefined/non-strings. */
internal fun parseJsString(raw: String?): String? {
    if (raw == null || raw == "null" || !raw.startsWith("\"")) return null
    val p = runCatching { pointJson.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonPrimitive }.getOrNull()
    return p?.takeIf { it.isString }?.content
}

@Composable
private fun BrowserTopBar(
    host: String,
    blockedCount: Int,
    inMyList: Boolean,
    navMode: NavMode,
    blockedJumpHost: String?,
    onHome: () -> Unit,
    onClose: () -> Unit,
    onToggleMyList: () -> Unit,
    onToggleNav: () -> Unit,
    onReload: () -> Unit,
    onAllowOnce: () -> Unit,
    onAllowAlways: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    Column(
        Modifier
            .fillMaxWidth()
            // Down past the last row goes back to the page.
            .onPreviewKeyEvent { k ->
                if (k.key == Key.DirectionDown && k.type == KeyEventType.KeyDown) {
                    if (!focusManager.moveFocus(FocusDirection.Down)) onClose()
                    true
                } else false
            }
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
