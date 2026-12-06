package tv.amiro.core.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinTest {
    @Test fun valid_fourDigits() = assertTrue(isValidPin("1234"))
    @Test fun invalid_letter() = assertFalse(isValidPin("12a4"))
    @Test fun invalid_length() { assertFalse(isValidPin("123")); assertFalse(isValidPin("12345")) }
    @Test fun verify_roundTrip() { val h = hashPin("4821"); assertTrue(verifyPin("4821", h)); assertFalse(verifyPin("4822", h)) }
    @Test fun verify_noPinSet_true() = assertTrue(verifyPin("0000", null))
}
