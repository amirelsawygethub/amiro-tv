package tv.amiro.app.ui

import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry

/** Sends a real key press through the activity, as the TV remote would. */
fun ComposeTestRule.press(keyCode: Int) {
    waitForIdle()
    InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(keyCode)
    waitForIdle()
}

const val DOWN = KeyEvent.KEYCODE_DPAD_DOWN
const val UP = KeyEvent.KEYCODE_DPAD_UP
const val RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT
const val LEFT = KeyEvent.KEYCODE_DPAD_LEFT
const val OK = KeyEvent.KEYCODE_DPAD_CENTER
const val MENU = KeyEvent.KEYCODE_MENU
const val BACK = KeyEvent.KEYCODE_BACK

/** Activates a TV component the way the OK button does (TV components ignore injected touches). */
fun SemanticsNodeInteraction.tvClick(): SemanticsNodeInteraction = performSemanticsAction(SemanticsActions.OnClick)
