package tv.amiro.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinTest {
    @Test fun validity() {
        assertTrue(isValidPin("1234"))
        assertFalse(isValidPin("12a4"))
        assertFalse(isValidPin("123"))
        assertFalse(isValidPin("12345"))
    }

    @Test fun hashAndVerify() {
        val h = hashPin("4321")
        assertEquals(64, h.length)
        assertTrue(verifyPin("4321", h))
        assertFalse(verifyPin("1234", h))
        assertTrue(verifyPin("anything", null))
    }
}
