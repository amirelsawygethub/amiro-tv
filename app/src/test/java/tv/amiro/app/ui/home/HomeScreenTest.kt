package tv.amiro.app.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.model.AppState
import tv.amiro.core.model.Site
import tv.amiro.core.model.WatchEntry

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule val rule = createComposeRule()

    private var state by mutableStateOf(AppState.defaults())
    private val opened = mutableListOf<String>()
    private var exited = false
    private var showHome by mutableStateOf(true)
    private val memory = mutableStateOf<String?>(null)

    private fun setUp(initial: AppState) {
        state = initial
        rule.setContent {
            AmiroTheme {
                if (showHome) HomeScreen(
                    focusMemory = memory,
                    state = state,
                    actions = HomeActions(
                        openSite = { opened += "site:${it.id}" },
                        openEntry = { opened += "entry:${it.url}" },
                        addSite = { opened += "add" },
                        editSite = { opened += "edit:${it.id}" },
                        openSettings = { opened += "settings" },
                        update = { t -> state = t(state) },
                        exit = { exited = true },
                    ),
                )
            }
        }
        rule.waitForIdle()
    }

    private fun press(keys: List<Key>) {
        keys.forEach { k -> rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }
    }

    private fun threeSites() = AppState.defaults().copy(
        sites = AppState.defaults().sites + Site("site3", "fmoviess.org", "https://fmoviess.org/"),
    )

    @Test fun firstLaunch_showsDefaultSites_focusOnFirst() {
        setUp(AppState.defaults())
        rule.onNodeWithText("cno.to").assertExists()
        rule.onNodeWithText("ok.ru").assertExists()
        rule.onNodeWithTag("site:cno").assertIsFocused()
    }

    @Test fun ok_opensFocusedSite() {
        setUp(AppState.defaults())
        press(listOf(Key.DirectionRight, Key.DirectionCenter))
        assertEquals(listOf("site:okru"), opened)
    }

    @Test fun removingMiddleSite_movesFocusToRightNeighbour() {
        setUp(threeSites())
        press(listOf(Key.DirectionRight, Key.Menu))
        rule.onNodeWithText("Remove").assertExists()
        press(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionCenter)) // Edit, Move left, Move right, Remove
        rule.onNodeWithText("Remove ok.ru?").assertExists()
        press(listOf(Key.DirectionCenter)) // confirm (Remove is focused)
        assertEquals(listOf("cno", "site3"), state.sites.map { it.id })
        rule.onNodeWithTag("site:site3").assertIsFocused()
    }

    @Test fun removingLastSite_movesFocusLeft() {
        setUp(threeSites())
        press(listOf(Key.DirectionRight, Key.DirectionRight, Key.Menu, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionCenter, Key.DirectionCenter))
        assertEquals(listOf("cno", "okru"), state.sites.map { it.id })
        rule.onNodeWithTag("site:okru").assertIsFocused()
    }

    @Test fun closingDialog_returnsFocusToTile() {
        setUp(AppState.defaults())
        press(listOf(Key.DirectionRight, Key.Menu))
        rule.onNodeWithText("Move left").assertExists()
        press(listOf(Key.Back))
        rule.onNodeWithText("Move left").assertDoesNotExist()
        rule.onNodeWithTag("site:okru").assertIsFocused()
    }

    @Test fun moveRight_reordersAndKeepsFocusOnMovedTile() {
        setUp(AppState.defaults())
        press(listOf(Key.Menu, Key.DirectionDown, Key.DirectionDown, Key.DirectionCenter)) // Move right
        assertEquals(listOf("okru", "cno"), state.sites.map { it.id })
        rule.onNodeWithTag("site:cno").assertIsFocused()
    }

    @Test fun hero_downLandsInFirstRow() {
        val entry = WatchEntry("https://cno.to/ep1", "cno", "Episode 1", null, 1)
        setUp(AppState.defaults().copy(continueWatching = listOf(entry)))
        rule.onNodeWithTag("hero:resume").assertIsFocused()
        press(listOf(Key.DirectionDown))
        rule.onNodeWithTag("entry:cw:https://cno.to/ep1").assertIsFocused()
        press(listOf(Key.DirectionCenter))
        assertEquals(listOf("entry:https://cno.to/ep1"), opened)
    }

    @Test fun emptyRowsHidden() {
        setUp(AppState.defaults())
        rule.onNodeWithText("Continue Watching").assertDoesNotExist()
        rule.onNodeWithText("My List").assertDoesNotExist()
        rule.onNodeWithText("Your Sites").assertExists()
    }

    @Test fun addSiteTile_opensEditor() {
        setUp(AppState.defaults())
        press(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionCenter))
        assertEquals(listOf("add"), opened)
    }

    @Test fun backOnHome_showsExitPrompt_backCancels_okExits() {
        setUp(AppState.defaults())
        press(listOf(Key.Back))
        rule.onNodeWithText("Exit Amiro TV?").assertExists()
        press(listOf(Key.Back))
        rule.onNodeWithText("Exit Amiro TV?").assertDoesNotExist()
        rule.onNodeWithTag("site:cno").assertIsFocused()
        press(listOf(Key.Back, Key.DirectionCenter))
        assertTrue(exited)
    }

    @Test fun entryOptions_removeFromRow() {
        val entry = WatchEntry("https://cno.to/ep1", "cno", "Episode 1", null, 1)
        setUp(AppState.defaults().copy(continueWatching = listOf(entry)))
        press(listOf(Key.DirectionDown, Key.Menu))
        rule.onNodeWithText("Remove from row").assertExists()
        press(listOf(Key.DirectionCenter))
        assertTrue(state.continueWatching.isEmpty())
        rule.onNodeWithTag("site:cno").assertIsFocused()
    }

    @Test fun returningToHome_restoresLastFocusedTile() {
        setUp(threeSites())
        press(listOf(Key.DirectionRight, Key.DirectionRight))
        rule.onNodeWithTag("site:site3").assertIsFocused()
        showHome = false
        rule.waitForIdle()
        showHome = true
        rule.waitForIdle()
        rule.onNodeWithTag("site:site3").assertIsFocused()
    }
}
