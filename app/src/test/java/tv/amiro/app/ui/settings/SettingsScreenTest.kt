package tv.amiro.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.model.AppState
import tv.amiro.core.model.BlockLevel
import tv.amiro.core.model.WatchEntry
import tv.amiro.core.security.hashPin

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {
    @get:Rule val rule = createComposeRule()
    private var state by mutableStateOf(AppState.defaults())
    private val events = mutableListOf<String>()

    private fun show(initial: AppState) {
        state = initial
        rule.setContent {
            AmiroTheme {
                SettingsScreen(
                    state = state,
                    versionName = "1.0.0",
                    actions = SettingsActions(
                        update = { t -> state = t(state) },
                        refreshFilters = { events += "filters" },
                        checkForUpdates = { events += "update" },
                        setPin = { events += "setPin" },
                        back = { events += "back" },
                    ),
                )
            }
        }
    }

    @Test fun clearHistory_asksThenClears() {
        show(AppState.defaults().copy(continueWatching = listOf(WatchEntry("https://cno.to/1", "cno", "E1", null, 1))))
        rule.onNodeWithTag("settings:clear-history").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Clear watch history?").assertExists()
        rule.onNodeWithTag("dialog:Clear").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(state.continueWatching.isEmpty())
    }

    @Test fun defaultBlockLevel_changes() {
        show(AppState.defaults())
        rule.onNodeWithTag("choice:default-block:STRICT").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(BlockLevel.STRICT, state.settings.defaultBlockLevel)
    }

    @Test fun pinOff_whenSet_removesPin() {
        show(AppState.defaults().let { it.copy(settings = it.settings.copy(pinHash = hashPin("1234"))) })
        rule.onNodeWithTag("settings:pin-off").performSemanticsAction(SemanticsActions.OnClick)
        assertNull(state.settings.pinHash)
    }

    @Test fun pinOn_requestsSetPin_andButtonsFireActions() {
        show(AppState.defaults())
        rule.onNodeWithTag("settings:pin-on").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("settings:filters").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("settings:update").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Version 1.0.0").assertExists()
        assertEquals(listOf("setPin", "filters", "update"), events)
    }
}
