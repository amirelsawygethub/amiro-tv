package tv.amiro.app.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.core.model.AppState
import tv.amiro.core.model.Site
import tv.amiro.core.model.WatchEntry

@RunWith(AndroidJUnit4::class)
class HomeFocusTest {
    @get:Rule val rule = createComposeRule()

    private fun threeSites() = AppState.defaults().copy(
        sites = AppState.defaults().sites + Site("x", "x.com", "https://x.com/"),
    )

    @Test fun firstLaunch_focusOnFirstSite() {
        rule.setContent { HomeTestHost(mutableStateOf(AppState.defaults()), Navigator()) }
        rule.waitForIdle()
        rule.onNodeWithTag("tile:site:cno").assertIsFocused()
    }

    @Test fun removingMiddleSite_focusMovesToRightNeighbour() {
        val state = mutableStateOf(threeSites())
        rule.setContent { HomeTestHost(state, Navigator()) }
        rule.press(RIGHT)
        rule.onNodeWithTag("tile:site:okru").assertIsFocused()
        rule.press(MENU)
        rule.press(DOWN); rule.press(DOWN); rule.press(DOWN) // Edit, Move left, Move right, Remove
        rule.press(OK)
        rule.onNodeWithText("Yes, remove").assertIsFocused()
        rule.press(OK)
        rule.waitForIdle()
        assertEquals(listOf("cno", "x"), state.value.sites.map { it.id })
        rule.onNodeWithTag("tile:site:x").assertIsFocused()
    }

    @Test fun removingLastSite_focusMovesLeft() {
        val state = mutableStateOf(threeSites())
        rule.setContent { HomeTestHost(state, Navigator()) }
        rule.press(RIGHT); rule.press(RIGHT)
        rule.onNodeWithTag("tile:site:x").assertIsFocused()
        rule.press(MENU)
        rule.press(DOWN); rule.press(DOWN); rule.press(DOWN) // Edit, Move left, Move right, Remove
        rule.press(OK)
        rule.onNodeWithText("Yes, remove").assertIsFocused()
        rule.press(OK)
        rule.waitForIdle()
        rule.onNodeWithTag("tile:site:okru").assertIsFocused()
    }

    @Test fun closingDialog_returnsFocusToOpeningTile() {
        rule.setContent { HomeTestHost(mutableStateOf(threeSites()), Navigator()) }
        rule.press(RIGHT)
        rule.press(MENU)
        rule.press(BACK)
        rule.onNodeWithTag("tile:site:okru").assertIsFocused()
    }

    @Test fun downFromHero_landsInFirstVisibleRow() {
        val withHistory = AppState.defaults().copy(
            continueWatching = listOf(WatchEntry("https://cno.to/a", "cno", "Movie A", null, 1)),
        )
        rule.setContent { HomeTestHost(mutableStateOf(withHistory), Navigator()) }
        rule.onNodeWithTag("hero:resume").assertIsFocused()
        rule.press(DOWN)
        rule.onNodeWithTag("tile:entry:https://cno.to/a").assertIsFocused()
    }
}
