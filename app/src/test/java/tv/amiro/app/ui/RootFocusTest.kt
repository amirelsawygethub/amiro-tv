package tv.amiro.app.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import tv.amiro.app.data.AppRepository
import tv.amiro.core.model.Site
import tv.amiro.core.model.WatchEntry
import tv.amiro.core.security.hashPin
import java.io.File

/** After any action that removes the focused button, focus must land somewhere so Back keeps working. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class RootFocusTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var repo: AppRepository

    private fun press(keys: List<Key>) = keys.forEach { k -> rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }
    private fun focus(tag: String) { rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.RequestFocus); rule.waitForIdle() }

    private fun root(start: Screen, setup: (AppRepository) -> Unit = {}): Navigator {
        repo = AppRepository(File(tmp.root, "s.json"), TestScope())
        setup(repo)
        val nav = Navigator()
        nav.go(start)
        rule.setContent { AmiroRoot(repo, nav, onExit = {}, versionName = "1.0.0") }
        rule.waitForIdle()
        return nav
    }

    @Test fun clearHistory_thenBack_returnsHome() {
        val nav = root(Screen.Settings) { r -> r.update { it.copy(continueWatching = listOf(WatchEntry("https://cno.to/1", "cno", "E1", null, 1))) } }
        focus("settings:clear-history")
        press(listOf(Key.DirectionCenter, Key.DirectionCenter)) // open, then "Clear"
        assertTrue(repo.state.value.continueWatching.isEmpty())
        rule.onNodeWithTag("settings:clear-history").assertIsFocused()
        press(listOf(Key.Back))
        assertEquals(Screen.Home, nav.current.value)
    }

    @Test fun pinOff_thenBack_returnsHome() {
        val nav = root(Screen.Settings) { r -> r.update { it.copy(settings = it.settings.copy(pinHash = hashPin("1234"))) } }
        focus("settings:pin-off")
        press(listOf(Key.DirectionCenter))
        assertNull(repo.state.value.settings.pinHash)
        rule.onNodeWithTag("settings:pin-on").assertIsFocused()
        press(listOf(Key.Back))
        assertEquals(Screen.Home, nav.current.value)
    }

    @Test fun dialogKeepsFocus_whenPressingUpPastFirstOption() {
        root(Screen.Settings) { r -> r.update { it.copy(continueWatching = listOf(WatchEntry("https://cno.to/1", "cno", "E1", null, 1))) } }
        focus("settings:clear-history")
        press(listOf(Key.DirectionCenter, Key.DirectionUp, Key.DirectionUp, Key.DirectionLeft))
        rule.onNodeWithTag("dialog:Clear").assertIsFocused()
    }

    @Test fun removingTrustedHost_movesFocusToSave_thenBackLeaves() {
        val site = Site("s1", "S", "https://cno.to/", trustedHosts = setOf("server2.net"))
        val nav = root(Screen.EditSite("s1")) { r -> r.update { it.copy(sites = listOf(site)) } }
        focus("trusted:remove:server2.net")
        press(listOf(Key.DirectionCenter))
        rule.onNodeWithTag("save").assertIsFocused()
        press(listOf(Key.Back))
        assertEquals(Screen.Home, nav.current.value)
    }
}
