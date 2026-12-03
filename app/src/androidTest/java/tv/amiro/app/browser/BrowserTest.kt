package tv.amiro.app.browser

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.filter.FilterEngine
import tv.amiro.core.filter.FilterSet
import tv.amiro.core.model.AppState
import tv.amiro.core.model.Site

/** Runs on an Android TV emulator: real WebView, local test pages served from the app's assets. */
@RunWith(AndroidJUnit4::class)
class BrowserTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val base = "https://appassets.androidplatform.net/assets/test/"
    private var session: BrowserSession? = null
    private var left = false
    private var state by mutableStateOf(AppState.defaults())

    @Before fun filters() {
        val e = FilterEngine.build(listOf(sequenceOf("||ads.amiro-test.invalid^", "##.ad-banner")))
        FilterProvider.setForTests(FilterSet(e, FilterEngine.EMPTY, FilterEngine.build(listOf(sequenceOf("||pop.amiro-test.invalid^")))))
    }

    private fun open(page: String) {
        val site = Site("t", "test", base + page)
        state = AppState.defaults().copy(sites = listOf(site))
        rule.setContent {
            AmiroTheme {
                BrowserScreen(site, base + page, state, { t -> state = t(state) }, onLeave = { left = true }, onSession = { session = it })
            }
        }
    }

    private fun waitFor(timeoutMs: Long = 180_000, cond: () -> Boolean) = rule.waitUntil(timeoutMs) { cond() }

    @Test fun blocksAdRequests() {
        open("ads.html")
        waitFor { session?.loading?.value == false }
        waitFor { (session?.blockedCount?.value ?: 0) >= 2 }
    }

    @Test fun refusesScriptPopups() {
        open("popup.html")
        waitFor { session?.loading?.value == false }
        waitFor { (session?.blockedCount?.value ?: 0) >= 1 }
    }

    @Test fun holdsBackCrossSiteRedirects() {
        open("redirect.html")
        waitFor { session?.blockedJump?.value == "https://other.invalid/landing" }
        assertTrue(session!!.currentUrl!!.endsWith("redirect.html"))
        rule.onNodeWithTag("browser:jump-toast").assertExists()
    }

    @Test fun unreachableSite_showsErrorPanel() {
        val site = Site("x", "x", "https://nothing-here.amiro-test.invalid/")
        state = AppState.defaults().copy(sites = listOf(site))
        rule.setContent { AmiroTheme { BrowserScreen(site, site.url, state, { t -> state = t(state) }, onLeave = { left = true }, onSession = { session = it }) } }
        waitFor { session?.error?.value != null }
        rule.onNodeWithTag("browser:retry").assertExists()
    }

    @Test fun backGoesThroughHistoryThenLeaves() {
        open("ads.html")
        waitFor { session?.loading?.value == false }
        rule.runOnUiThread { KeyRouterTestHelper.press(android.view.KeyEvent.KEYCODE_BACK) }
        rule.waitForIdle()
        assertTrue("first page has no history, so Back leaves", left)
    }

    @Test fun linkJumping_movesAndClicks() {
        open("grid.html")
        waitFor { session?.loading?.value == false }
        // First Right highlights the first link, then Right, Down, OK opens link "11".
        listOf(
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
            android.view.KeyEvent.KEYCODE_DPAD_DOWN, android.view.KeyEvent.KEYCODE_DPAD_CENTER,
        ).forEach { k ->
            rule.runOnUiThread { KeyRouterTestHelper.press(k) }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            Thread.sleep(1500)
        }
        waitFor { session?.currentUrl?.endsWith("#11") == true }
        assertEquals(true, session?.currentUrl?.endsWith("#11"))
    }
}

class LongPressTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Google TV remotes have no Menu key: holding OK must open the top bar, and must not also click. */
    @Test fun holdingOk_opensTopBar() {
        var session: BrowserSession? = null
        val site = Site("t", "test", "https://appassets.androidplatform.net/assets/test/grid.html")
        FilterProvider.setForTests(FilterSet(FilterEngine.EMPTY, FilterEngine.EMPTY, FilterEngine.EMPTY))
        rule.setContent { AmiroTheme { BrowserScreen(site, site.url, AppState.defaults(), {}, onLeave = {}, onSession = { session = it }) } }
        rule.waitUntil(180_000) { session?.loading?.value == false }
        val t = android.os.SystemClock.uptimeMillis()
        val c = android.view.KeyEvent.KEYCODE_DPAD_CENTER
        rule.runOnUiThread {
            KeyRouter.dispatch(android.view.KeyEvent(t, t, android.view.KeyEvent.ACTION_DOWN, c, 0))
            KeyRouter.dispatch(android.view.KeyEvent(t, t + 500, android.view.KeyEvent.ACTION_DOWN, c, 1))
            KeyRouter.dispatch(android.view.KeyEvent(t, t + 900, android.view.KeyEvent.ACTION_UP, c, 0))
        }
        rule.waitForIdle()
        rule.onNodeWithTag("browser:topbar").assertExists()
        Thread.sleep(1500)
        assertTrue("holding OK must not click the page", session!!.currentUrl!!.endsWith("grid.html"))
    }
}

object KeyRouterTestHelper {
    fun press(code: Int) {
        KeyRouter.dispatch(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code))
        KeyRouter.dispatch(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code))
    }
}
