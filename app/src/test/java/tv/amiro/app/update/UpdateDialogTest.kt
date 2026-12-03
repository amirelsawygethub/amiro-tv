package tv.amiro.app.update

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import tv.amiro.app.data.AppRepository
import tv.amiro.app.ui.AmiroRoot
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.RootServices
import tv.amiro.core.update.ReleaseInfo
import java.io.File

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class UpdateDialogTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private val offer = MutableStateFlow<ReleaseInfo?>(ReleaseInfo("9.9.9", "https://example.invalid/a.apk", "Better home screen"))
    private val installed = mutableListOf<String>()

    private fun show() {
        val repo = AppRepository(File(tmp.root, "s.json"), TestScope())
        rule.setContent {
            AmiroRoot(
                repo, Navigator(), onExit = {}, versionName = "1.0.0",
                services = RootServices(updateOffer = offer, installUpdate = { installed += it.version }, dismissUpdate = { offer.value = null }),
            )
        }
        rule.waitForIdle()
    }

    private fun press(k: Key) { rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    @Test fun later_dismisses_andFocusReturnsHome() {
        show()
        rule.onNodeWithText("Amiro TV 9.9.9 is available").assertExists()
        press(Key.DirectionDown) // Install now -> Later
        press(Key.DirectionCenter)
        rule.onNodeWithText("Amiro TV 9.9.9 is available").assertDoesNotExist()
        rule.onNodeWithTag("site:cno").assertIsFocused()
    }

    @Test fun installNow_startsInstall() {
        show()
        press(Key.DirectionCenter)
        assertEquals(listOf("9.9.9"), installed)
    }
}
