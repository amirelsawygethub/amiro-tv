package tv.amiro.app.browser

import kotlinx.coroutines.flow.MutableStateFlow

data class ErrorInfo(val url: String, val host: String?, val message: String)

/** Observable state of the single live browser page. */
class BrowserState {
    val blockedCount = MutableStateFlow(0)
    /** Host of the last blocked jump to another site, shown in the "Blocked a jump" panel. */
    val blockedRedirect = MutableStateFlow<String?>(null)
    val blockedRedirectUrl = MutableStateFlow<String?>(null)
    val isFullscreen = MutableStateFlow(false)
    val error = MutableStateFlow<ErrorInfo?>(null)
    val pageTitle = MutableStateFlow("")
    val pageImage = MutableStateFlow<String?>(null)
    val currentUrl = MutableStateFlow<String?>(null)
    val pointerMode = MutableStateFlow(false)
    /** Pointer position in WebView pixels; negative until first shown. */
    val pointerX = MutableStateFlow(-1f)
    val pointerY = MutableStateFlow(-1f)
    /** True once the page's remote-navigation script has focused an element. */
    val navReady = MutableStateFlow(false)
    /** og:title (or document title) reported by the page, for Continue Watching. */
    val metaTitle = MutableStateFlow<String?>(null)
    /** Seconds of playback reported by the page (in steps of 5). */
    val playedSeconds = MutableStateFlow(0)
    /** Last synthesized tap, for diagnostics. */
    val lastTap = MutableStateFlow<Pair<Float, Float>?>(null)
    /** Diagnostics: remote keys handled by the browser screen. */
    val keyLog = MutableStateFlow("")
    /** Bumped when the WebView is recreated after a renderer crash. */
    val webViewGeneration = MutableStateFlow(0)
}
