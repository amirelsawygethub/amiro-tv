package tv.amiro.app.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import tv.amiro.core.browser.cosmeticInjectionJs
import tv.amiro.core.browser.desktopUserAgent
import tv.amiro.core.browser.resourceTypeFor
import tv.amiro.core.filter.FilterEngine
import tv.amiro.core.filter.cosmeticCssFor
import tv.amiro.core.filter.genericSelectorsFor
import tv.amiro.core.nav.NavDecision
import tv.amiro.core.net.hostOf
import java.io.ByteArrayInputStream

/** Callbacks from the page that the screen acts on (all delivered on the main thread). */
interface PageEvents {
    fun onVideoProgress(playedSeconds: Double)
    fun onShowFullscreen(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onHideFullscreen()
}

/**
 * The single WebView the app uses. Ad blocking, popup and redirect protection, error handling,
 * page scripts and the "real tap" used for remote clicks all live here.
 */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class AmiroWebView(context: Context, private val session: BrowserSession, private val events: PageEvents) : WebView(context) {

    private val pageScript: String = context.assets.open("js/amiro-page.js").bufferedReader().use { it.readText() }
    private val documentStartSupported = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    private val assetLoader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    /** Set once the renderer has died; a dead WebView must only be destroyed, never loaded again. */
    @Volatile var rendererGone = false
        private set
    private var cssInjectedFor: String? = null
    /** Host of the page whose generic hiding rules are tracked in [injectedGeneric] (main thread only). */
    private var cosmeticHost: String? = null
    private val injectedGeneric = HashSet<String>()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(0xFF0B0F14.toInt())
        with(settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowFileAccess = false
            allowContentAccess = false
            userAgentString = userAgentFor(context)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(this, "amiroBridge", setOf("*")) { _: WebView, message: WebMessageCompat, origin: Uri, isMainFrame: Boolean, _: JavaScriptReplyProxy ->
                handleMessage(message.data ?: return@addWebMessageListener, isMainFrame, origin.host)
            }
        }
        if (documentStartSupported) {
            WebViewCompat.addDocumentStartJavaScript(this, pageScript, setOf("*"))
        }
        webViewClient = Client()
        webChromeClient = Chrome()
    }

    fun userAgentFor(context: Context): String {
        val def = WebSettings.getDefaultUserAgent(context)
        return if (session.site.mobileLayout) def else desktopUserAgent(def)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) session.onPageTouch()
        return super.dispatchTouchEvent(event)
    }

    fun js(script: String, result: ((String?) -> Unit)? = null) = evaluateJavascript(script) { result?.invoke(it) }

    private var moveInFlight = false
    private var moveStartedAt = 0L
    private val queuedMoves = ArrayDeque<Pair<String, (Boolean) -> Unit>>()

    /**
     * Moves the page highlight; [onResult] gets false when nothing lies that way. Moves run one at a time: up to
     * two separate presses wait their turn, and auto-repeats of a held key ([repeat]) are dropped while one is
     * running, so holding a key on a slow page never builds a backlog that keeps moving after release.
     */
    fun move(dir: String, repeat: Boolean = false, onResult: (Boolean) -> Unit = {}) {
        val now = SystemClock.uptimeMillis()
        if (moveInFlight && now - moveStartedAt < MOVE_TIMEOUT_MS) {
            if (repeat) return
            if (queuedMoves.size >= MAX_QUEUED_MOVES) queuedMoves.removeLast()
            queuedMoves.addLast(dir to onResult)
            return
        }
        moveInFlight = true
        moveStartedAt = now
        evaluateJavascript("window.__amiro ? __amiro.move('$dir') : false") { r ->
            moveInFlight = false
            onResult(r == "true")
            queuedMoves.removeFirstOrNull()?.let { (d, cb) -> move(d, false, cb) }
        }
    }

    /** A real tap at a point in this view's pixels, so sites see a genuine user gesture. */
    fun tapAt(x: Float, y: Float) {
        val down = SystemClock.uptimeMillis()
        fun ev(action: Int, t: Long) = MotionEvent.obtain(down, t, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
        ev(MotionEvent.ACTION_DOWN, down).also { dispatchTouchEvent(it); it.recycle() }
        postDelayed({ ev(MotionEvent.ACTION_UP, SystemClock.uptimeMillis()).also { dispatchTouchEvent(it); it.recycle() } }, 40)
    }

    private fun handleMessage(data: String, isMainFrame: Boolean, originHost: String? = null) {
        val o = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return
        when (o["type"]?.jsonPrimitive?.contentOrNull) {
            "progress" -> o["played"]?.jsonPrimitive?.doubleOrNull?.let(events::onVideoProgress)
            "tap" -> if (isMainFrame) o["href"]?.jsonPrimitive?.contentOrNull?.let(session::onPageTapHref)
            "tokens" -> if (isMainFrame) o["t"]?.jsonPrimitive?.contentOrNull?.let { onPageTokens(originHost, it) }
            "full" -> if (isMainFrame) session.setPseudoFullscreen(o["on"]?.jsonPrimitive?.contentOrNull == "true")
            "meta" -> if (isMainFrame) session.onMeta(
                PageMeta(
                    title = o["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().take(200),
                    image = o["image"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") },
                    icon = o["icon"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") },
                ),
            )
        }
    }

    /** Page helpers and ad-hiding CSS, once per page (the CSS for a host is built once and cached). */
    private fun injectPageHelpers(view: WebView, url: String) {
        if (cssInjectedFor == url) return
        cssInjectedFor = url
        if (!documentStartSupported) view.evaluateJavascript(pageScript, null)
        val host = hostOf(url) ?: return
        // Now the new document is the one scripts reach: start its generic rules afresh and have it report
        // its classes and ids again (anything it sent before this point went to the previous document).
        cosmeticHost = host
        injectedGeneric.clear()
        val js = cachedCosmeticJs(host)
        if (js.isNotEmpty()) view.evaluateJavascript(js, null)
        view.evaluateJavascript("window.__amiro && __amiro.resendTokens && __amiro.resendTokens()", null)
    }

    /**
     * The page reported classes and ids it uses ([tokens], space-separated `.class` / `#id`): add the generic
     * hiding rules keyed by them that this page does not have yet. Runs on the main thread.
     */
    private fun onPageTokens(originHost: String?, tokens: String) {
        val host = cosmeticHost ?: return
        if (originHost != null && !originHost.equals(host, ignoreCase = true)) return
        val list = tokens.split(' ').filter { it.length > 1 }
        if (list.isEmpty()) return
        val fresh = genericSelectorsFor(FilterProvider.current(), session.site, host, list).filter { injectedGeneric.add(it) }
        if (fresh.isEmpty()) return
        evaluateJavascript(cosmeticInjectionJs(FilterEngine.toCss(fresh), extra = true), null)
    }

    private fun cachedCosmeticJs(host: String): String {
        val filters = FilterProvider.current()
        val key = "${System.identityHashCode(filters)}|${session.site.blockLevel}|$host"
        synchronized(cssCache) { cssCache[key]?.let { return it } }
        val js = cosmeticInjectionJs(cosmeticCssFor(filters, session.site, host))
        synchronized(cssCache) { cssCache[key] = js }
        return js
    }

    private companion object {
        val cssCache = object : LinkedHashMap<String, String>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 24
        }
        const val CATCHER_TIMEOUT_MS = 10_000L
        const val MOVE_TIMEOUT_MS = 1_000L
        const val MAX_QUEUED_MOVES = 2
    }

    private inner class Client : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val url = request.url
            if (url.host == "appassets.androidplatform.net") return assetLoader.shouldInterceptRequest(url)
            if (request.isForMainFrame) return null
            val type = resourceTypeFor(url.toString(), request.requestHeaders["Accept"], false)
            return if (session.shouldBlock(url.toString(), type)) {
                WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            } else null
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            return session.decideNavigation(request.url.toString(), request.isRedirect, request.hasGesture()) == NavDecision.BLOCK_REDIRECT
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            cssInjectedFor = null
            cosmeticHost = hostOf(url)
            injectedGeneric.clear()
            session.onPageStarted(url)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            session.onUrlChanged(url)
        }

        override fun onPageCommitVisible(view: WebView, url: String) = injectPageHelpers(view, url)

        override fun onPageFinished(view: WebView, url: String) {
            injectPageHelpers(view, url)
            session.onPageFinished()
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            val host = request.url.host ?: request.url.toString()
            val detail = when (error.errorCode) {
                ERROR_HOST_LOOKUP, ERROR_CONNECT, ERROR_TIMEOUT ->
                    "Check the TV's internet connection. The site may also be down or blocked by your provider."
                else -> error.description?.toString() ?: "The page could not be loaded."
            }
            session.onMainFrameError(ErrorInfo("Can't reach $host", detail, request.url.toString()))
        }

        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            val mainHost = hostOf(session.currentUrl ?: "")
            if (mainHost == null || hostOf(error.url) == mainHost) {
                session.onMainFrameError(
                    ErrorInfo("This site isn't secure", "Its security certificate is not valid, so Amiro TV did not open it.", error.url),
                )
            }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            rendererGone = true
            session.onRendererGone()
            return true
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (!isUserGesture) { session.popupBlocked(); return false }
            // A link the user chose that targets a new window: open it here if it stays on the site.
            val catcher = WebView(view.context)
            var done = false
            fun finish() { if (!done) { done = true; catcher.destroy() } }
            catcher.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    if (session.decideNavigation(url, false, hasGesture = true) == NavDecision.ALLOW) view.loadUrl(url)
                    v.post { finish() }
                    return true
                }
            }
            // A window that never navigates would otherwise leak.
            view.postDelayed({ finish() }, CATCHER_TIMEOUT_MS)
            (resultMsg.obj as WebView.WebViewTransport).webView = catcher
            resultMsg.sendToTarget()
            return true
        }

        override fun onReceivedTitle(view: WebView, title: String?) { if (title != null) session.onTitle(title) }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) = events.onShowFullscreen(view, callback)
        override fun onHideCustomView() = events.onHideFullscreen()

        override fun onPermissionRequest(request: PermissionRequest) = request.deny()

        // Ad scripts love alert/confirm loops; never let them take over the screen.
        override fun onJsAlert(view: WebView, url: String, message: String, result: JsResult): Boolean { result.confirm(); return true }
        override fun onJsConfirm(view: WebView, url: String, message: String, result: JsResult): Boolean { result.cancel(); return true }
        override fun onJsBeforeUnload(view: WebView, url: String, message: String, result: JsResult): Boolean { result.confirm(); return true }

        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }
}
