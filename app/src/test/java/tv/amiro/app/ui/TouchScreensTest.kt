package tv.amiro.app.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import tv.amiro.app.data.AppRepository
import tv.amiro.app.ui.pin.PinEntryScreen
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.model.WatchEntry
import tv.amiro.core.security.hashPin
import java.io.File

/** Settings, Add Site and the PIN pad driven by finger on a 10-inch landscape tablet. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class TouchScreensTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private fun root(start: Screen, setup: (AppRepository) -> Unit = {}): Pair<Navigator, AppRepository> {
        val repo = AppRepository(File(tmp.root, "s.json"), TestScope())
        setup(repo)
        val nav = Navigator().apply { go(start) }
        rule.setContent { AmiroRoot(repo, nav, onExit = {}, versionName = "1.0.0") }
        rule.waitForIdle()
        return nav to repo
    }

    @Test fun settings_clearHistoryByTouch() {
        val (_, repo) = root(Screen.Settings) { r -> r.update { it.copy(continueWatching = listOf(WatchEntry("https://cno.to/1", "cno", "E1", null, 1))) } }
        rule.onNodeWithTag("settings:clear-history").performClick()
        rule.onNodeWithTag("dialog:Clear").performClick()
        assertTrue(repo.state.value.continueWatching.isEmpty())
    }

    @Test fun addSite_typeAndSaveByTouch() {
        val (nav, repo) = root(Screen.EditSite(null))
        rule.onNodeWithTag("field:address").performClick()
        rule.onNodeWithTag("field:address").performTextInput("fmoviess.org")
        rule.onNodeWithTag("choice:block:STRICT").performClick()
        rule.onNodeWithTag("save").performClick()
        val added = repo.state.value.sites.last()
        assertEquals("https://fmoviess.org/", added.url)
        assertEquals(tv.amiro.core.model.BlockLevel.STRICT, added.blockLevel)
        assertEquals(Screen.Home, nav.current.value)
    }

    @Test fun pinPad_byTouch() {
        var ok = false
        rule.setContent { AmiroTheme { PinEntryScreen(hashPin("1234"), onSuccess = { ok = true }, onCancel = {}) } }
        listOf("1", "2", "3", "4").forEach { rule.onNodeWithTag("pin:$it").performClick() }
        assertTrue(ok)
    }
}
