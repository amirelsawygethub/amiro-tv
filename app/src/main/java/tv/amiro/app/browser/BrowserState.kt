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
    /** Bumped when the WebView is recreated after a renderer crash. */
    val webViewGeneration = MutableStateFlow(0)
}
