package tv.amiro.app.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.model.AppState

/** A 10-inch tablet in landscape: everything must work with a finger, no remote. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class HomeTouchTest {
    @get:Rule val rule = createComposeRule()
    private var state by mutableStateOf(AppState.defaults())
    private val opened = mutableListOf<String>()

    private fun show() {
        rule.setContent {
            AmiroTheme {
                HomeScreen(
                    state = state,
                    actions = HomeActions(
                        openSite = { opened += "site:${it.id}" },
                        openEntry = { opened += "entry:${it.url}" },
                        addSite = { opened += "add" },
                        editSite = { opened += "edit:${it.id}" },
                        openSettings = { opened += "settings" },
                        update = { t -> state = t(state) },
                        exit = {},
                    ),
                )
            }
        }
        rule.waitForIdle()
    }

    @Test fun tapSiteTile_opensSite() {
        show()
        rule.onNodeWithTag("site:cno").performClick()
        assertEquals(listOf("site:cno"), opened)
    }

    @Test fun tapAddAndSettings() {
        show()
        rule.onNodeWithTag("add-site").performClick()
        rule.onNodeWithTag("settings").performClick()
        assertEquals(listOf("add", "settings"), opened)
    }

    @Test fun longPressSiteTile_showsOptions_andTapRemoveWorks() {
        show()
        rule.onNodeWithTag("site:okru").performTouchInput { longClick() }
        rule.onNodeWithText("Remove").performClick()
        rule.onNodeWithTag("dialog:Remove").performClick()
        assertEquals(listOf("cno"), state.sites.map { it.id })
    }
}
