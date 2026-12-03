package tv.amiro.app.ui.pin

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.security.hashPin

@RunWith(AndroidJUnit4::class)
class PinScreenTest {
    @get:Rule val rule = createComposeRule()
    private var ok = false
    private var setHash: String? = null
    private var clock = 1_000_000L

    private fun type(pin: String) = pin.forEach { rule.onNodeWithTag("pin:$it").performSemanticsAction(SemanticsActions.OnClick) }

    @Test fun enter_wrongRefused_rightAccepted() {
        rule.setContent { AmiroTheme { PinEntryScreen(pinHash = hashPin("4321"), onSuccess = { ok = true }, onCancel = {}, now = { clock }) } }
        type("1111")
        rule.onNodeWithText("Wrong PIN. Try again.").assertExists()
        assertFalse(ok)
        type("4321")
        assertTrue(ok)
    }

    @Test fun enter_threeWrong_locksFor30s() {
        rule.setContent { AmiroTheme { PinEntryScreen(pinHash = hashPin("4321"), onSuccess = { ok = true }, onCancel = {}, now = { clock }) } }
        repeat(3) { type("1111") }
        rule.onNodeWithText("Too many attempts. Try again in 30 seconds.").assertExists()
        type("4321")
        assertFalse(ok)
        clock += 31_000
        type("4321")
        assertTrue(ok)
    }

    @Test fun set_requiresMatchingConfirmation() {
        rule.setContent { AmiroTheme { PinSetScreen(onSet = { setHash = it }, onCancel = {}) } }
        rule.onNodeWithText("Choose a 4-digit PIN").assertExists()
        type("1234")
        rule.onNodeWithText("Enter the PIN again").assertExists()
        type("1235")
        rule.onNodeWithText("PINs did not match. Choose a 4-digit PIN").assertExists()
        type("1234"); type("1234")
        assertEquals(hashPin("1234"), setHash)
    }

    @Test fun delete_removesLastDigit() {
        rule.setContent { AmiroTheme { PinEntryScreen(pinHash = hashPin("4321"), onSuccess = { ok = true }, onCancel = {}, now = { clock }) } }
        type("439")
        rule.onNodeWithTag("pin:del").performSemanticsAction(SemanticsActions.OnClick)
        type("21")
        assertTrue(ok)
    }
}
