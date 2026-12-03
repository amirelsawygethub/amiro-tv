package tv.amiro.app.ui.site

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.model.BlockLevel
import tv.amiro.core.model.Site

@RunWith(AndroidJUnit4::class)
class EditSiteScreenTest {
    @get:Rule val rule = createComposeRule()
    private var saved: Site? = null
    private var cancelled = false

    private fun show(site: Site?) {
        rule.setContent {
            AmiroTheme { EditSiteScreen(site = site, newId = "site9", onSave = { saved = it }, onCancel = { cancelled = true }) }
        }
    }

    @Test fun newSite_normalisesAddress_andDefaultsNameToHost() {
        show(null)
        rule.onNodeWithTag("field:address").performTextInput(" OK.RU/video ")
        rule.onNodeWithTag("save").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(Site("site9", "ok.ru", "https://ok.ru/video"), saved)
    }

    @Test fun invalidAddress_showsMessage_andDoesNotSave() {
        show(null)
        rule.onNodeWithTag("field:address").performTextInput("x")
        rule.onNodeWithTag("save").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Enter a web address like cno.to").assertExists()
        assertNull(saved)
    }

    @Test fun editSite_keepsIdAndAppliesChoices() {
        show(Site("cno", "cno.to", "https://cno.to/", trustedHosts = setOf("player.net")))
        rule.onNodeWithTag("field:name").performTextReplacement("CNO")
        rule.onNodeWithTag("choice:block:STRICT").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("choice:layout:mobile").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("trusted:remove:player.net").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save").performSemanticsAction(SemanticsActions.OnClick)
        val s = saved!!
        assertEquals("cno", s.id)
        assertEquals("CNO", s.name)
        assertEquals(BlockLevel.STRICT, s.blockLevel)
        assertTrue(s.mobileLayout)
        assertTrue(s.trustedHosts.isEmpty())
    }

    @Test fun changingAddress_clearsSavedLogo() {
        show(Site("cno", "cno.to", "https://cno.to/", logoUrl = "https://cno.to/icon.png"))
        rule.onNodeWithTag("field:address").performTextReplacement("cno.tv")
        rule.onNodeWithTag("save").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("https://cno.tv/", saved!!.url)
        assertNull(saved!!.logoUrl)
    }

    @Test fun cancel() {
        show(null)
        rule.onNodeWithTag("cancel").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(cancelled)
    }
}
