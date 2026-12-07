package tv.amiro.app.browser

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.AppTestHost
import tv.amiro.app.ui.Navigator

@RunWith(AndroidJUnit4::class)
class BlockingTest {
    @get:Rule val rule = createComposeRule()

    @Before fun filters() = installTestFilters()

    @Test fun adScript_isBlocked_andCounted() {
        val site = testSite("ads.html")
        val nav = Navigator()
        rule.setContent { AppTestHost(stateWith(site), nav) }
        val b = rule.openBrowser(nav, site)
        rule.waitUntil(15_000) { b.state.blockedCount.value >= 1 }
        assertEquals(1, b.state.blockedCount.value)
    }

    @Test fun popup_isRefused_andCounted() {
        val site = testSite("popup.html")
        val nav = Navigator()
        rule.setContent { AppTestHost(stateWith(site), nav) }
        val b = rule.openBrowser(nav, site)
        rule.waitUntil(15_000) { b.state.blockedCount.value >= 1 }
        assertTrue(b.state.blockedCount.value >= 1)
    }

    @Test fun scriptRedirect_toOtherSite_isBlocked_andPanelShown() {
        val site = testSite("redirect.html")
        val nav = Navigator()
        rule.setContent { AppTestHost(stateWith(site), nav) }
        val b = rule.openBrowser(nav, site)
        rule.waitUntil(15_000) { b.state.blockedRedirect.value != null }
        assertEquals("other.invalid", b.state.blockedRedirect.value)
        rule.onNodeWithText("Blocked a jump to other.invalid", substring = true).assertIsDisplayed()
        rule.runOnIdle { assertTrue(b.currentUrl()!!.endsWith("redirect.html")) }
    }

    @Test fun genericHidingRules_applyToElementsOnThePage_includingLateOnes() {
        val site = testSite("cosmetic.html")
        val nav = Navigator()
        rule.setContent { AppTestHost(stateWith(site), nav) }
        val b = rule.openBrowser(nav, site)
        val js = "[getComputedStyle(document.querySelector('.amiro-test-ad')).display," +
            "(document.querySelector('.amiro-late-ad')?getComputedStyle(document.querySelector('.amiro-late-ad')).display:'missing')," +
            "getComputedStyle(document.getElementById('keep')).display].join(',')"
        var result = ""
        rule.waitUntil(15_000) {
            rule.runOnUiThread { b.webView.evaluateJavascript(js) { result = it.trim('"') } }
            result == "none,none,block"
        }
        assertEquals("none,none,block", result)
    }
}
