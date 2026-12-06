package tv.amiro.app.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.core.model.AppState

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun firstLaunch_showsDefaultSitesAndAddTile_hidesEmptyRows() {
        rule.setContent { HomeTestHost(mutableStateOf(AppState.defaults()), Navigator()) }
        rule.onNodeWithText("cno.to").assertIsDisplayed()
        rule.onNodeWithText("ok.ru").assertIsDisplayed()
        rule.onNodeWithTag("tile:add").assertIsDisplayed()
        rule.onNodeWithText("Continue Watching").assertDoesNotExist()
        rule.onNodeWithText("My List").assertDoesNotExist()
        rule.onNodeWithTag("hero:resume").assertDoesNotExist()
    }

    @Test fun okOnSite_opensBrowser() {
        val nav = Navigator()
        rule.setContent { HomeTestHost(mutableStateOf(AppState.defaults()), nav) }
        rule.press(OK)
        assertEquals(Screen.Browser("cno", "https://cno.to/"), nav.current.value)
    }

    @Test fun backOnHome_showsExitDialog_okExits_backCancels() {
        var exited = false
        rule.setContent { HomeTestHost(mutableStateOf(AppState.defaults()), Navigator(), onExit = { exited = true }) }
        rule.press(BACK)
        rule.onNodeWithText("Exit Amiro TV?").assertIsDisplayed()
        rule.press(BACK)
        rule.onNodeWithText("Exit Amiro TV?").assertDoesNotExist()
        rule.press(BACK)
        rule.onNodeWithTag("exit:ok").assertIsDisplayed()
        rule.press(OK)
        assertTrue(exited)
    }
}
