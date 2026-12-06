package tv.amiro.app.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.core.model.AppState

@RunWith(AndroidJUnit4::class)
class EditSiteTest {
    @get:Rule val rule = createComposeRule()

    @Test fun addingMessyAddress_storesNormalisedUrl_andReturnsHome() {
        val state = mutableStateOf(AppState.defaults())
        val nav = Navigator()
        rule.setContent { AppTestHost(state, nav) }
        rule.runOnIdle { nav.go(Screen.EditSite(null)) }
        rule.onNodeWithTag("edit:address").performTextInput(" OK.RU/video ")
        rule.onNodeWithTag("edit:save").performClick()
        rule.waitForIdle()
        val added = state.value.sites.last()
        assertEquals(3, state.value.sites.size)
        assertEquals("https://ok.ru/video", added.url)
        assertEquals("ok.ru", added.name)
        assertEquals(Screen.Home, nav.current.value)
    }

    @Test fun invalidAddress_showsMessage_andDoesNotSave() {
        val state = mutableStateOf(AppState.defaults())
        val nav = Navigator()
        rule.setContent { AppTestHost(state, nav) }
        rule.runOnIdle { nav.go(Screen.EditSite(null)) }
        rule.onNodeWithTag("edit:address").performTextInput("x")
        rule.onNodeWithTag("edit:save").performClick()
        rule.onNodeWithText("Enter a web address like cno.to").assertIsDisplayed()
        assertEquals(2, state.value.sites.size)
        assertEquals(Screen.EditSite(null), nav.current.value)
    }

    @Test fun editingExistingSite_updatesIt() {
        val state = mutableStateOf(AppState.defaults())
        val nav = Navigator()
        rule.setContent { AppTestHost(state, nav) }
        rule.runOnIdle { nav.go(Screen.EditSite("cno")) }
        rule.onNodeWithTag("edit:name").performTextClearance()
        rule.onNodeWithTag("edit:name").performTextInput("Cinema")
        rule.onNodeWithTag("edit:save").performClick()
        rule.waitForIdle()
        assertEquals("Cinema", state.value.sites.first { it.id == "cno" }.name)
        assertEquals(2, state.value.sites.size)
    }
}
