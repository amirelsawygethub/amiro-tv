package tv.amiro.app.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import tv.amiro.app.data.AppRepository
import tv.amiro.core.security.hashPin
import java.io.File

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class RootPinTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private fun press(keys: List<Key>) = keys.forEach { k -> rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    private fun root(pin: String?): Navigator {
        val repo = AppRepository(File(tmp.root, "s.json"), TestScope())
        if (pin != null) repo.update { it.copy(settings = it.settings.copy(pinHash = hashPin(pin))) }
        val nav = Navigator()
        rule.setContent { AmiroRoot(repo, nav, onExit = {}, versionName = "1.0.0") }
        rule.waitForIdle()
        return nav
    }

    @Test fun withPin_settingsAsksForPin_thenOpens() {
        val nav = root("1234")
        press(listOf(Key.DirectionUp, Key.DirectionCenter))
        rule.onNodeWithText("PIN required").assertExists()
        press(listOf(Key.DirectionCenter, Key.DirectionRight, Key.DirectionCenter, Key.DirectionRight, Key.DirectionCenter)) // 1 2 3
        rule.onNodeWithTag("pin:4").assertExists()
        press(listOf(Key.DirectionDown, Key.DirectionLeft, Key.DirectionLeft, Key.DirectionCenter)) // 4
        assertEquals(Screen.Settings, nav.current.value)
    }

    @Test fun withoutPin_settingsOpensDirectly() {
        val nav = root(null)
        press(listOf(Key.DirectionUp, Key.DirectionCenter))
        assertEquals(Screen.Settings, nav.current.value)
    }

    @Test fun addSite_savesAndReturnsHome() {
        val nav = root(null)
        press(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionCenter))
        assertEquals(Screen.EditSite(null), nav.current.value)
        press(listOf(Key.Back))
        assertEquals(Screen.Home, nav.current.value)
    }
}
