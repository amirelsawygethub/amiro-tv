package tv.amiro.core.security

import java.security.MessageDigest

fun isValidPin(pin: String): Boolean = pin.length == 4 && pin.all { it in '0'..'9' }

fun hashPin(pin: String): String =
    MessageDigest.getInstance("SHA-256").digest("amiro:$pin".toByteArray()).joinToString("") { "%02x".format(it) }

/** True when no PIN is set ([hash] null) or [pin] matches. */
fun verifyPin(pin: String, hash: String?): Boolean = hash == null || hashPin(pin) == hash
