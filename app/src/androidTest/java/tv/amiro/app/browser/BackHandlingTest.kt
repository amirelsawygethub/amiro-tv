package tv.amiro.app.browser

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.AppTestHost
import tv.amiro.app.ui.BACK
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.app.ui.press

@RunWith(AndroidJUnit4::class)
class BackHandlingTest {
    /** Real tap in the middle of [view] (page1's link covers the whole page). */
    private fun tapCenter(view: View) {
        val loc = IntArray(2)
        rule.runOnIdle { view.getLocationOnScreen(loc) }
        val x = loc[0] + view.width / 2f
        val y = loc[1] + view.height / 2f
        val t = SystemClock.uptimeMillis()
        val inst = InstrumentationRegistry.getInstrumentation()
        inst.sendPointerSync(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
        inst.sendPointerSync(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0))
    }

    @get:Rule val rule = createComposeRule()

    @Test fun back_leavesFullscreen_thenGoesBackInHistory_thenHome_thenExitPrompt() {
        val site = testSite("page1.html")
        val nav = Navigator()
        rule.setContent { AppTestHost(stateWith(site), nav) }
        val b = rule.openBrowser(nav, site)
        rule.waitUntil("page one loaded", 15_000) { b.state.pageTitle.value == "Page one" }

        // A real key press gives the navigation user activation, as on the TV; scripted clicks create skippable history.
        tapCenter(b.webView)
        rule.waitUntil("page two loaded", 15_000) { b.state.pageTitle.value == "Page two" }

        rule.runOnIdle { b.simulateFullscreen(View(b.context)) }
        rule.waitUntil("fullscreen entered", 5_000) { b.state.isFullscreen.value }

        rule.press(BACK)
        rule.waitUntil("fullscreen left", 5_000) { !b.state.isFullscreen.value }
        assertEquals("Page two", b.state.pageTitle.value)

        var before = ""
        rule.runOnIdle { before = "canGoBack=${b.canGoBack()} url=${b.currentUrl()} focus=${b.webView.rootView.findFocus()?.javaClass?.simpleName}" }
        rule.press(BACK)
        try {
            rule.waitUntil("back to page one", 15_000) { b.state.pageTitle.value == "Page one" }
        } catch (e: Throwable) {
            var after = ""
            rule.runOnIdle { after = "nav=${nav.current.value} url=${b.currentUrl()} title=${b.state.pageTitle.value} error=${b.state.error.value} fs=${b.state.isFullscreen.value}" }
            throw AssertionError("before[$before] after[$after]", e)
        }
        assertTrue(nav.current.value is Screen.Browser)

        rule.press(BACK)
        rule.waitUntil("returned home", 5_000) { nav.current.value == Screen.Home }

        rule.press(BACK)
        rule.onNodeWithText("Exit Amiro TV?").assertIsDisplayed()
        assertFalse(nav.current.value is Screen.Browser)
    }
}
