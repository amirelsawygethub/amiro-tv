package tv.amiro.app.browser

import android.view.KeyEvent
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.AppTestHost
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.press
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class VideoTest {
    @get:Rule val rule = createComposeRule()

    private fun BrowserController.query(js: String): String {
        val latch = CountDownLatch(1)
        var out = ""
        rule.runOnIdle { webView.evaluateJavascript(js) { out = it; latch.countDown() } }
        latch.await(5, TimeUnit.SECONDS)
        return out
    }

    private fun focusName(b: BrowserController): String {
        var f = ""
        rule.runOnIdle { f = b.webView.rootView.findFocus()?.javaClass?.simpleName ?: "none" }
        return f
    }

    @Test fun elevenSecondsOfPlayback_addsContinueWatchingEntry_withOgTitle() {
        val site = testSite("video.html")
        val state = stateWith(site)
        val nav = Navigator()
        rule.setContent { AppTestHost(state, nav) }
        rule.openBrowser(nav, site)
        rule.waitUntil("continue watching entry", 25_000) { state.value.continueWatching.isNotEmpty() }
        val entry = state.value.continueWatching.first()
        assertEquals("Test Clip", entry.title)
        assertEquals(TEST_BASE + "video.html", entry.url)
    }

    @Test fun mediaPlayPause_togglesVideo() {
        val site = testSite("video.html")
        val nav = Navigator()
        rule.setContent { AppTestHost(stateWith(site), nav) }
        val b = rule.openBrowser(nav, site)
        rule.waitUntil("video playing", 15_000) { b.query("document.getElementById('v').paused") == "false" }
        rule.press(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        rule.waitUntil("video paused", 5_000) { b.query("document.getElementById('v').paused") == "true" }
        Thread.sleep(2_000)
        assertEquals("pause holds", "true", b.query("document.getElementById('v').paused"))
        rule.press(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        try {
            rule.waitUntil("video playing again", 5_000) { b.query("document.getElementById('v').paused") == "false" }
        } catch (e: Throwable) {
            throw AssertionError("keys=${b.state.keyLog.value} focus=${focusName(b)} diag=" + b.query("JSON.stringify({ev:window.__amiroEv,am:typeof window.__amiro,play:window.__amiroPlay,rs:document.getElementById('v').readyState,ended:document.getElementById('v').ended,ct:document.getElementById('v').currentTime,ua:navigator.userActivation&&navigator.userActivation.hasBeenActive})"), e)
        }
    }
}
