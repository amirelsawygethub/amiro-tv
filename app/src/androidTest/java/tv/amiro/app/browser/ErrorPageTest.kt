package tv.amiro.app.browser

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.AppTestHost
import tv.amiro.app.ui.Navigator
import tv.amiro.core.model.Site

@RunWith(AndroidJUnit4::class)
class ErrorPageTest {
    @get:Rule val rule = createComposeRule()

    @Test fun unreachableHost_showsErrorPanel_withRetryFocused() {
        val site = Site("bad", "Bad", "https://unreachable.amiro-test.invalid/")
        val nav = Navigator()
        rule.setContent { AppTestHost(stateWith(site), nav) }
        val b = rule.openBrowser(nav, site)
        rule.waitUntil(20_000) { b.state.error.value != null }
        rule.onNodeWithTag("error:retry").assertIsDisplayed()
        rule.onNodeWithTag("error:home").assertIsDisplayed()
        rule.waitForIdle()
        rule.onNodeWithTag("error:retry").assertIsFocused()
    }
}
