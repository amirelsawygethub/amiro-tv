package tv.amiro.app.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.core.model.AppState
import tv.amiro.core.security.hashPin

@RunWith(AndroidJUnit4::class)
class PinTest {
    @get:Rule val rule = createComposeRule()

    private fun enter(pin: String) = pin.forEach { rule.onNodeWithTag("pin:$it").performClick() }

    @Test fun pinSet_settingsAsksForPin_wrongRefused_rightOpens() {
        val hash = hashPin("1234")
        val state = mutableStateOf(AppState.defaults().let { it.copy(settings = it.settings.copy(pinHash = hash)) })
        val nav = Navigator()
        rule.setContent { AppTestHost(state, nav) }
        rule.runOnIdle { nav.goGuarded(Screen.Settings, hash) }
        rule.onNodeWithTag("pin:pad").assertIsDisplayed()
        enter("9999")
        rule.onNodeWithText("Wrong PIN").assertIsDisplayed()
        assertEquals(Screen.PinGate(Screen.Settings), nav.current.value)
        enter("1234")
        rule.waitForIdle()
        assertEquals(Screen.Settings, nav.current.value)
    }

    @Test fun settingPin_requiresMatchingConfirmation() {
        val state = mutableStateOf(AppState.defaults())
        val nav = Navigator()
        rule.setContent { AppTestHost(state, nav) }
        rule.runOnIdle { nav.go(Screen.Settings) }
        rule.onNodeWithTag("settings:pin").performClick()
        enter("1234")
        enter("5678")
        rule.onNodeWithText("PINs do not match. Try again.").assertIsDisplayed()
        assertNull(state.value.settings.pinHash)
        enter("1234")
        enter("1234")
        rule.waitForIdle()
        assertEquals(hashPin("1234"), state.value.settings.pinHash)
        assertEquals(Screen.Settings, nav.current.value)
    }
}
