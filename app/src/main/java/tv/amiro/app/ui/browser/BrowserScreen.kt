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
import androidx.compose.ui.input.key.onPreviewKeyEvent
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
import tv.amiro.app.browser.PointerOverlay
import tv.amiro.app.browser.TopBar
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.app.ui.theme.Background
import tv.amiro.app.ui.theme.Surface
import tv.amiro.core.library.isInMyList
import tv.amiro.core.library.recordWatch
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

    var fullscreenHost by remember { mutableStateOf<FrameLayout?>(null) }
    fun focusPage() {
        val target = if (controller.customView != null) fullscreenHost ?: controller.webView else controller.webView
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

    // Remote keys while the page has focus: link jumping or pointer, OK, media keys, Menu (bar / pointer), Back.
    var lastMenuUp by remember { mutableStateOf(0L) }
    LaunchedEffect(controller, generation) {
        controller.webView.setOnKeyListener { v, code, event ->
            bs.keysAtPage.value += 1
            val up = event.action == KeyEvent.ACTION_UP
            val down = event.action == KeyEvent.ACTION_DOWN
            val pointerOn = bs.pointerMode.value
            when (code) {
                KeyEvent.KEYCODE_MENU -> {
                    if (up) {
                        val now = event.eventTime
                        if (now - lastMenuUp < 600) {
                            bs.pointerMode.value = !bs.pointerMode.value
                            barVisible = false
                            lastMenuUp = 0
                        } else {
                            barVisible = !barVisible
                            lastMenuUp = now
                        }
                    }
                    true
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (up) backDispatcher?.onBackPressed()
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { if (down) controller.media("togglePlay()"); true }
                KeyEvent.KEYCODE_MEDIA_PLAY -> { if (down) controller.media("play()"); true }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> { if (down) controller.media("pause()"); true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { if (down) controller.media("seek(-30)"); true }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (down) controller.media("seek(30)"); true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (up) {
                        if (pointerOn) controller.tap(bs.pointerX.value, bs.pointerY.value) else controller.clickFocused()
                    }
                    true
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (down) {
                        if (pointerOn) {
                            movePointer(controller, code, event.repeatCount, v.width, v.height, v.resources.displayMetrics.density)
                        } else {
                            val dir = when (code) {
                                KeyEvent.KEYCODE_DPAD_UP -> "up"
                                KeyEvent.KEYCODE_DPAD_DOWN -> "down"
                                KeyEvent.KEYCODE_DPAD_LEFT -> "left"
                                else -> "right"
                            }
                            controller.move(dir) { moved -> if (!moved && dir == "up") barVisible = true }
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }
    val pointerX by bs.pointerX.collectAsState()
    val pointerY by bs.pointerY.collectAsState()
    LaunchedEffect(pointer) {
        if (pointer && bs.pointerX.value < 0) {
            val w = controller.webView
            bs.pointerX.value = w.width / 2f
            bs.pointerY.value = w.height / 2f
        }
    }

    // Continue Watching: record after 10 s of playback (page-reported), or 10 s in fullscreen for cross-origin players.
    val played by bs.playedSeconds.collectAsState()
    val metaTitle by bs.metaTitle.collectAsState()
    fun recordWatch() {
        val url = controller.currentUrl() ?: return
        val entryTitle = metaTitle ?: title.ifBlank { site.name }
        onUpdate { it.recordWatch(WatchEntry(url, site.id, entryTitle, image ?: site.logoUrl, System.currentTimeMillis())) }
    }
    LaunchedEffect(played) {
        if (played == 10 || (played > 10 && played % 60 == 0)) recordWatch()
    }
    LaunchedEffect(fullscreen) {
        if (fullscreen) {
            delay(10_000)
            if (bs.isFullscreen.value && bs.playedSeconds.value < 10) recordWatch()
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

    Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { bs.keysAtCompose.value += 1; false }) {
        key(generation) {
            AndroidView(
                factory = { controller.webView.also { (it.parent as? ViewGroup)?.removeView(it) } },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (pointer && !fullscreen && error == null && pointerX >= 0) PointerOverlay(pointerX, pointerY)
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
                            isFocusable = true
                            isFocusableInTouchMode = true
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                            (view.parent as? ViewGroup)?.removeView(view)
                            addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                            setOnKeyListener { _, code, event ->
                                val down = event.action == KeyEvent.ACTION_DOWN
                                when (code) {
                                    KeyEvent.KEYCODE_BACK -> { if (!down) backDispatcher?.onBackPressed(); true }
                                    KeyEvent.KEYCODE_DPAD_LEFT -> { if (down) controller.media("seek(-10)"); true }
                                    KeyEvent.KEYCODE_DPAD_RIGHT -> { if (down) controller.media("seek(10)"); true }
                                    KeyEvent.KEYCODE_MEDIA_REWIND -> { if (down) controller.media("seek(-30)"); true }
                                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (down) controller.media("seek(30)"); true }
                                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                        if (down) controller.media("togglePlay()"); true
                                    }
                                    KeyEvent.KEYCODE_MEDIA_PLAY -> { if (down) controller.media("play()"); true }
                                    KeyEvent.KEYCODE_MEDIA_PAUSE -> { if (down) controller.media("pause()"); true }
                                    else -> false
                                }
                            }
                            fullscreenHost = this
                            post { requestFocus() }
                        }
                    },
                    modifier = Modifier.fillMaxSize().background(Background),
                )
            }
        }
    }
}

/** Moves the pointer by 24 dp (72 dp while held); at an edge the page scrolls instead. */
private fun movePointer(controller: BrowserController, code: Int, repeat: Int, w: Int, h: Int, density: Float) {
    val bs = controller.state
    val step = (if (repeat > 0) 72 else 24) * density
    var x = bs.pointerX.value
    var y = bs.pointerY.value
    when (code) {
        KeyEvent.KEYCODE_DPAD_LEFT -> x -= step
        KeyEvent.KEYCODE_DPAD_RIGHT -> x += step
        KeyEvent.KEYCODE_DPAD_UP -> y -= step
        KeyEvent.KEYCODE_DPAD_DOWN -> y += step
    }
    val margin = 8 * density
    when {
        y < margin -> { controller.evaluate("window.scrollBy(0, -Math.round(window.innerHeight * 0.4))"); y = margin }
        y > h - margin -> { controller.evaluate("window.scrollBy(0, Math.round(window.innerHeight * 0.4))"); y = h - margin }
    }
    bs.pointerX.value = x.coerceIn(margin, w - margin)
    bs.pointerY.value = y
}
