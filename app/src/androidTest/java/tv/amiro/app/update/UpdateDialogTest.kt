package tv.amiro.app.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.AppContent
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.OK
import tv.amiro.app.ui.RIGHT
import tv.amiro.app.ui.press
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.model.AppState
import tv.amiro.core.update.ReleaseInfo

@RunWith(AndroidJUnit4::class)
class UpdateDialogTest {
    @get:Rule val rule = createComposeRule()

    @Test fun availableUpdate_showsDialog_laterDismisses_focusBackOnHome() {
        var pending by mutableStateOf<ReleaseInfo?>(ReleaseInfo("9.9.9", "https://example.com/a.apk", "Fixes"))
        rule.setContent {
            AmiroTheme {
                AppContent(
                    state = AppState.defaults(), nav = Navigator(), onUpdate = {}, onExit = {},
                    pendingUpdate = pending, onInstallUpdate = {}, onDismissUpdate = { pending = null },
                )
            }
        }
        rule.onNodeWithText("Amiro TV 9.9.9 is available.").assertIsDisplayed()
        rule.onNodeWithTag("update:install").assertIsFocused()
        rule.press(RIGHT)
        rule.onNodeWithTag("update:later").assertIsFocused()
        rule.press(OK)
        rule.onNodeWithText("Amiro TV 9.9.9 is available.").assertDoesNotExist()
        rule.waitForIdle()
        rule.onNodeWithTag("tile:site:cno").assertIsFocused()
    }
}
