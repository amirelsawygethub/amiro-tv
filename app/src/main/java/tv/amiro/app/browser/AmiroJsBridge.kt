package tv.amiro.app.browser

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface

/** Receives playback and page metadata from amiro-video.js, and page class and id tokens from amiro-cosmetic.js. */
class AmiroJsBridge(
    private val state: BrowserState,
    private val cosmeticHandler: (host: String, tokens: List<String>) -> Unit = { _, _ -> },
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onVideoPlaying(seconds: Double) {
        main.post { state.playedSeconds.value = seconds.toInt() }
    }

    @JavascriptInterface
    fun onVideoStarted() = Unit

    /** Space-separated `.class` and `#id` tokens newly seen on the page. Handled on this (background) thread. */
    @JavascriptInterface
    fun onCosmeticTokens(host: String, tokens: String) {
        val list = tokens.split(' ').filter { it.length > 1 }
        if (list.isNotEmpty()) cosmeticHandler(host, list)
    }

    @JavascriptInterface
    fun onMeta(title: String, image: String?) {
        main.post {
            if (title.isNotBlank()) state.metaTitle.value = title.take(200)
            state.pageImage.value = image?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        }
    }
}
