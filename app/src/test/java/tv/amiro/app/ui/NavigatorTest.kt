package tv.amiro.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigatorTest {
    @Test fun startsHome_backFalseAtHome() {
        val n = Navigator()
        assertEquals(Screen.Home, n.current.value)
        assertFalse(n.back())
    }

    @Test fun backReturnsToPrevious() {
        val n = Navigator()
        n.go(Screen.Settings)
        n.go(Screen.EditSite(null))
        assertTrue(n.back())
        assertEquals(Screen.Settings, n.current.value)
        assertTrue(n.back())
        assertEquals(Screen.Home, n.current.value)
    }

    @Test fun replace_doesNotGrowStack() {
        val n = Navigator()
        n.go(Screen.PinGate(Screen.Settings))
        n.replace(Screen.Settings)
        assertTrue(n.back())
        assertEquals(Screen.Home, n.current.value)
    }

    @Test fun home_clearsStack() {
        val n = Navigator()
        n.go(Screen.Settings); n.go(Screen.EditSite("cno"))
        n.home()
        assertEquals(Screen.Home, n.current.value)
        assertFalse(n.back())
    }
}
