package tv.amiro.app.ui.pin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.core.model.AppState
import tv.amiro.core.security.hashPin
import tv.amiro.core.security.verifyPin

enum class PinMode { ENTER, SET, CONFIRM }

/** 3x4 number pad. Calls [onComplete] as soon as four digits are entered. */
@Composable
fun PinPad(title: String, message: String?, enabled: Boolean, onComplete: (String) -> Unit) {
    var digits by remember(title) { mutableStateOf("") }
    val first = remember { FocusRequester() }
    fun press(d: Char) {
        if (!enabled) return
        val next = digits + d
        if (next.length == 4) { digits = ""; onComplete(next) } else digits = next
    }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("● ".repeat(digits.length) + "○ ".repeat(4 - digits.length), color = Color.White, fontSize = 36.sp)
        Text(message ?: " ", color = Color(0xFFFF6B6B), fontSize = 18.sp)
        Column(Modifier.testTag("pin:pad"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'), listOf('D', '0', ' ')).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { c ->
                        when (c) {
                            ' ' -> Column(Modifier.size(96.dp, 64.dp)) {}
                            'D' -> Button(
                                onClick = { digits = digits.dropLast(1) },
                                modifier = Modifier.size(96.dp, 64.dp).testTag("pin:del"),
                            ) { Text("⌫", fontSize = 22.sp) }
                            else -> Button(
                                onClick = { press(c) },
                                modifier = Modifier.size(96.dp, 64.dp).testTag("pin:$c")
                                    .let { if (c == '1') it.focusRequester(first) else it },
                            ) { Text(c.toString(), fontSize = 24.sp) }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { awaitFrame(); runCatching { first.requestFocus() } }
}

private const val MAX_ATTEMPTS = 3
private const val LOCK_MS = 30_000L

/** Asks for the PIN before opening [next]. Three wrong tries lock the pad for 30 seconds. */
@Composable
fun PinGateScreen(next: Screen, state: AppState, nav: Navigator) {
    BackHandler { nav.back() }
    var wrong by remember { mutableIntStateOf(0) }
    var lockedUntil by remember { mutableLongStateOf(0L) }
    var message by remember { mutableStateOf<String?>(null) }
    val locked = System.currentTimeMillis() < lockedUntil
    if (locked) {
        LaunchedEffect(lockedUntil) {
            delay(lockedUntil - System.currentTimeMillis())
            lockedUntil = 0; message = null
        }
    }
    PinPad(title = "Enter PIN", message = message, enabled = !locked) { pin ->
        if (verifyPin(pin, state.settings.pinHash)) {
            nav.unlock()
            if (next == Screen.Home) nav.back() else nav.replace(next)
        } else {
            wrong++
            if (wrong >= MAX_ATTEMPTS) {
                wrong = 0
                lockedUntil = System.currentTimeMillis() + LOCK_MS
                message = "Too many tries. Wait 30 seconds."
            } else {
                message = "Wrong PIN"
            }
        }
    }
}

/** Choose a new PIN, then confirm it. */
@Composable
fun SetPinScreen(nav: Navigator, onUpdate: ((AppState) -> AppState) -> Unit) {
    BackHandler { nav.back() }
    var mode by remember { mutableStateOf(PinMode.SET) }
    var firstPin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val title = if (mode == PinMode.SET) "Choose a 4-digit PIN" else "Enter the same PIN again"
    PinPad(title = title, message = message, enabled = true) { pin ->
        if (mode == PinMode.SET) {
            firstPin = pin; message = null; mode = PinMode.CONFIRM
        } else if (pin == firstPin) {
            val hash = hashPin(pin)
            onUpdate { it.copy(settings = it.settings.copy(pinHash = hash)) }
            nav.unlock()
            nav.back()
        } else {
            message = "PINs do not match. Try again."
            mode = PinMode.SET
        }
    }
}
