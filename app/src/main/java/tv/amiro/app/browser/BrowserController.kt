package tv.amiro.app.browser

import android.content.Context
import android.net.Uri
import android.os.Message
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.net.http.SslError
import androidx.annotation.VisibleForTesting
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import tv.amiro.app.filters.FilterProvider
import tv.amiro.core.filter.classifyRequest
import tv.amiro.core.filter.shouldBlockRequest
import tv.amiro.core.model.BlockLevel
import tv.amiro.core.model.Site
import tv.amiro.core.nav.NavDecision
import tv.amiro.core.nav.decideTopLevelNavigation
import tv.amiro.core.net.hostOf
import java.io.ByteArrayInputStream
import kotlinx.coroutines.flow.update

/** Lets instrumentation tests reach the live browser. */
@VisibleForTesting
object BrowserTestHook {
    @Volatile var current: BrowserController? = null
}

/**
 * Owns the one live WebView: ad and popup blocking, redirect protection, errors, fullscreen video and renderer
 * crash recovery. All WebView calls happen on the main thread except [AmiroWebViewClient.shouldInterceptRequest].
 */
class BrowserController(val context: Context, site: Site, val state: BrowserState) {
    @Volatile var site: Site = site
    @Volatile private var pageUrlForFilters: String = site.url
    @Volatile private var pageHost: String? = hostOf(site.url)

    /** Generic hiding selectors already added to the current page; guarded by itself. */
    private val injectedGeneric = HashSet<String>()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** Base hiding CSS (site rules plus unkeyed generic rules) for the last host, reused across its pages. */
    private var baseCssKey: Any? = null
    private var baseCss: String = ""

    private val assetLoader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .build()

    var webView: WebView = newWebView()
        private set

    var customView: View? = null
        private set
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    /** Extra page scripts (remote navigation, video hooks) injected after each page commits. */
    var pageScripts: List<String> = emptyList()
    var onPageCommitted: (() -> Unit)? = null

    private fun newWebView(): WebView = createAmiroWebView(context, site.mobileLayout).also {
        it.webViewClient = AmiroWebViewClient()
        it.webChromeClient = AmiroChromeClient()
        it.addJavascriptInterface(AmiroJsBridge(state, ::onCosmeticTokens), "AmiroBridge")
    }

    init {
        pageScripts = listOf("js/amiro-cosmetic.js", "js/amiro-nav.js", "js/amiro-video.js").mapNotNull { name ->
            runCatching { context.assets.open(name).bufferedReader().use { it.readText() } }.getOrNull()
        }
    }

    private fun runPageScripts(view: WebView) {
        pageScripts.forEach { view.evaluateJavascript(it, null) }
        view.evaluateJavascript("window.__amiro && window.__amiro.ready()") { state.navReady.value = it == "true" }
    }

    private var moveInFlight = false
    private var moveStartedAt = 0L
    private val queuedMoves = ArrayDeque<Pair<String, (Boolean) -> Unit>>()

    /**
     * Moves the page focus ring; [onResult] gets false when nothing lies in that direction. Moves run one at a
     * time: up to two separate presses wait their turn, and auto-repeats from a held key ([repeat]) are dropped
     * while a move is still running, so holding a key never builds a backlog.
     */
    fun move(dir: String, repeat: Boolean = false, onResult: (Boolean) -> Unit = {}) {
        val now = android.os.SystemClock.uptimeMillis()
        if (moveInFlight && now - moveStartedAt < MOVE_TIMEOUT_MS) {
            if (repeat) return
            if (queuedMoves.size >= MAX_QUEUED_MOVES) queuedMoves.removeLast()
            queuedMoves.addLast(dir to onResult)
            return
        }
        moveInFlight = true
        moveStartedAt = now
        webView.evaluateJavascript("window.__amiro ? window.__amiro.move('$dir') : false") { result ->
            moveInFlight = false
            onResult(result == "true")
            queuedMoves.removeFirstOrNull()?.let { (d, cb) -> move(d, false, cb) }
        }
    }

    /** Clicks the focused element with a real tap so the page sees genuine user input. */
    fun clickFocused() {
        webView.evaluateJavascript("window.__amiro ? JSON.stringify(window.__amiro.clickPoint()) : null") { raw ->
            val pt = raw?.trim('"')?.removePrefix("[")?.removeSuffix("]")?.split(',')?.mapNotNull { it.trim().toFloatOrNull() }
            if (pt != null && pt.size == 2) tap(pt[0], pt[1])
        }
    }

    fun media(command: String) {
        webView.evaluateJavascript("window.__amiro && window.__amiro.$command", null)
    }

    /** Dispatches a touch tap at WebView pixel coordinates. */
    fun tap(x: Float, y: Float) {
        val t = android.os.SystemClock.uptimeMillis()
        listOf(android.view.MotionEvent.ACTION_DOWN to t, android.view.MotionEvent.ACTION_UP to t + 40).forEach { (action, time) ->
            val e = android.view.MotionEvent.obtain(t, time, action, x, y, 0)
            e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            webView.dispatchTouchEvent(e)
            e.recycle()
        }
    }

    fun load(url: String) {
        state.error.value = null
        webView.loadUrl(url)
    }

    fun currentUrl(): String? = webView.url

    fun evaluate(js: String) = webView.evaluateJavascript(js, null)

    fun canGoBack(): Boolean = webView.canGoBack()

    fun goBack() {
        state.error.value = null
        webView.goBack()
        // Pages restored from the back-forward cache do not always report their title again.
        listOf(150L, 600L, 1500L).forEach { delay -> webView.postDelayed({ refreshFromView(webView) }, delay) }
    }

    private fun refreshFromView(view: WebView) {
        view.url?.let { state.currentUrl.value = it }
        view.title?.takeIf { it.isNotBlank() && !it.startsWith("http") }?.let { state.pageTitle.value = it }
    }

    fun retry() {
        val failed = state.error.value?.url ?: webView.url ?: site.url
        load(failed)
    }

    fun allowBlockedOnce() {
        val url = state.blockedRedirectUrl.value ?: return
        clearBlockedRedirect()
        load(url)
    }

    fun clearBlockedRedirect() {
        state.blockedRedirect.value = null
        state.blockedRedirectUrl.value = null
    }

    fun exitFullscreen() {
        val cb = customViewCallback
        hideCustomView()
        cb?.onCustomViewHidden()
    }

    @VisibleForTesting
    fun simulateFullscreen(view: View) {
        webView.webChromeClient?.onShowCustomView(view, object : WebChromeClient.CustomViewCallback {
            override fun onCustomViewHidden() = Unit
        })
    }

    private fun hideCustomView() {
        customView = null
        customViewCallback = null
        state.isFullscreen.value = false
    }

    fun destroy() {
        if (BrowserTestHook.current === this) BrowserTestHook.current = null
        hideCustomView()
        webView.stopLoading()
        webView.destroy()
    }

    private fun recreateAfterCrash() {
        val url = webView.url ?: site.url
        runCatching { webView.destroy() }
        webView = newWebView()
        moveInFlight = false
        queuedMoves.clear()
        state.webViewGeneration.update { it + 1 }
        load(url)
    }

    private fun cosmeticEngines(filters: tv.amiro.core.filter.FilterSet) = when (site.blockLevel) {
        BlockLevel.RELAXED -> emptyList()
        BlockLevel.STANDARD -> listOf(filters.standard)
        BlockLevel.STRICT -> listOf(filters.standard, filters.strictExtra)
    }

    /**
     * Adds the page's base hiding CSS once. Generic rules keyed by a class or id arrive later through
     * [onCosmeticTokens], so a page never carries thousands of unused selectors.
     */
    private fun injectCosmetics(view: WebView) {
        val filters = FilterProvider.filters.value ?: return
        val host = hostOf(view.url ?: return) ?: return
        pageHost = host
        val engines = cosmeticEngines(filters)
        val key = listOf(host, site.blockLevel) + engines
        if (key != baseCssKey) {
            baseCss = engines.joinToString("\n") { it.cosmeticCss(host) }.trim()
            baseCssKey = key
        }
        if (baseCss.isBlank()) return
        val js = "(function(){if(document.getElementById('__amiro_css'))return;var s=document.createElement('style');" +
            "s.id='__amiro_css';s.textContent=" + JSONObject.quote(baseCss) + ";(document.head||document.documentElement).appendChild(s);})();"
        view.evaluateJavascript(js, null)
    }

    /** Called on a WebView background thread with class and id tokens the page reported. */
    private fun onCosmeticTokens(host: String, tokens: List<String>) {
        val filters = FilterProvider.filters.value ?: return
        val current = pageHost ?: return
        if (!host.equals(current, ignoreCase = true)) return
        val fresh = synchronized(injectedGeneric) {
            cosmeticEngines(filters).flatMap { it.genericSelectorsFor(current, tokens) }.filter { injectedGeneric.add(it) }
        }
        if (fresh.isEmpty()) return
        val css = tv.amiro.core.filter.FilterEngine.toCss(fresh)
        val js = "(function(){var s=document.createElement('style');s.className='__amiro_cssg';s.textContent=" +
            JSONObject.quote(css) + ";(document.head||document.documentElement).appendChild(s);})();"
        main.post { if (pageHost == current) webView.evaluateJavascript(js, null) }
    }

    private inner class AmiroWebViewClient : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val uri: Uri = request.url
            if (uri.host == ASSET_HOST) return assetLoader.shouldInterceptRequest(uri)
            if (request.isForMainFrame) return null
            val filters = FilterProvider.filters.value ?: return null
            val url = uri.toString()
            val type = classifyRequest(url, false, request.requestHeaders["Accept"])
            if (!shouldBlockRequest(filters, site, url, pageUrlForFilters, type)) return null
            state.blockedCount.update { it + 1 }
            return WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            val target = request.url.toString()
            return when (decideTopLevelNavigation(site, view.url, target, request.isRedirect)) {
                NavDecision.ALLOW -> false
                NavDecision.BLOCK_REDIRECT -> {
                    val scheme = request.url.scheme?.lowercase()
                    if (scheme == "http" || scheme == "https") {
                        state.blockedRedirect.value = request.url.host
                        state.blockedRedirectUrl.value = target
                    }
                    state.blockedCount.update { it + 1 }
                    true
                }
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
            pageUrlForFilters = url
            pageHost = hostOf(url)
            synchronized(injectedGeneric) { injectedGeneric.clear() }
            state.navReady.value = false
            state.metaTitle.value = null
            state.playedSeconds.value = 0
            state.blockedCount.value = 0
            state.currentUrl.value = url
            state.pageImage.value = null
        }

        override fun onPageCommitVisible(view: WebView, url: String) {
            // The old document can no longer report classes, so start the new page's generic set from scratch.
            synchronized(injectedGeneric) { injectedGeneric.clear() }
            injectCosmetics(view)
            runPageScripts(view)
            onPageCommitted?.invoke()
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            refreshFromView(view)
        }

        override fun onPageFinished(view: WebView, url: String) {
            refreshFromView(view)
            injectCosmetics(view)
            runPageScripts(view)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            val url = request.url.toString()
            state.error.value = ErrorInfo(url, request.url.host, describe(error.errorCode, request.url.host))
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
            if (!request.isForMainFrame) return
            val code = errorResponse.statusCode
            // 403 and 503 are often bot-check pages that must render; only clear server failures become errors.
            if (code in 500..599 && code != 503) {
                state.error.value = ErrorInfo(request.url.toString(), request.url.host,
                    "${request.url.host ?: "The site"} is having problems (error $code). Try again in a moment.")
            }
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            val host = hostOf(error.url)
            state.error.value = ErrorInfo(error.url, host, "The secure connection to ${host ?: "this site"} could not be verified.")
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            if (view === webView) recreateAfterCrash()
            return true
        }
    }

    private inner class AmiroChromeClient : WebChromeClient() {
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            state.blockedCount.update { it + 1 }
            return false
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            if (!title.isNullOrBlank() && !title.startsWith("http")) state.pageTitle.value = title
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (customView != null) {
                callback.onCustomViewHidden()
                return
            }
            customView = view
            customViewCallback = callback
            state.isFullscreen.value = true
        }

        override fun onHideCustomView() = hideCustomView()
    }

    companion object {
        const val ASSET_HOST = "appassets.androidplatform.net"
        private const val MOVE_TIMEOUT_MS = 1_000L
        private const val MAX_QUEUED_MOVES = 2

        fun describe(code: Int, host: String?): String {
            val h = host ?: "the site"
            return when (code) {
                WebViewClient.ERROR_HOST_LOOKUP -> "Can't find $h. Check the internet connection or the address."
                WebViewClient.ERROR_CONNECT, WebViewClient.ERROR_TIMEOUT -> "Can't connect to $h right now."
                WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> "The secure connection to $h failed."
                else -> "Couldn't open $h."
            }
        }
    }
}
