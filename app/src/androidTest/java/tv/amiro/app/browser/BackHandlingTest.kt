package tv.amiro.app.browser

import android.view.View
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
    @get:Rule val rule = createComposeRule()

    @Test fun back_leavesFullscreen_thenGoesBackInHistory_thenHome_thenExitPrompt() {
        val site = testSite("page1.html")
        val nav = Navigator()
        rule.setContent { AppTestHost(stateWith(site), nav) }
        val b = rule.openBrowser(nav, site)
        rule.waitUntil("page one loaded", 15_000) { b.state.pageTitle.value == "Page one" }

        // A real key press gives the navigation user activation, as on the TV; scripted clicks create skippable history.
        // App-initiated loads create normal history; Chromium marks script-initiated entries without user activation as skippable.
        rule.runOnIdle { b.load(TEST_BASE + "page2.html") }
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
