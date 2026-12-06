package tv.amiro.app.browser

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface

/** Receives playback and page metadata from amiro-video.js. Calls arrive on a WebView thread and are moved to main. */
class AmiroJsBridge(private val state: BrowserState) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onVideoPlaying(seconds: Double) {
        main.post { state.playedSeconds.value = seconds.toInt() }
    }

    @JavascriptInterface
    fun onVideoStarted() = Unit

    @JavascriptInterface
    fun onMeta(title: String, image: String?) {
        main.post {
            if (title.isNotBlank()) state.metaTitle.value = title.take(200)
            state.pageImage.value = image?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        }
    }
}
