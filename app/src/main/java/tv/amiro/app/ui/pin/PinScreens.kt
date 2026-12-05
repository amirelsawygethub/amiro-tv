package tv.amiro.app.ui.pin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import tv.amiro.app.ui.components.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import tv.amiro.app.ui.components.onBackKey
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.core.security.hashPin
import tv.amiro.core.security.verifyPin

private const val LOCK_MS = 30_000L
private const val MAX_ATTEMPTS = 3

@Composable
fun PinEntryScreen(pinHash: String?, onSuccess: () -> Unit, onCancel: () -> Unit, now: () -> Long = System::currentTimeMillis) {
    var message by remember { mutableStateOf("Enter your PIN") }
    var failures by remember { mutableIntStateOf(0) }
    var lockedUntil by remember { mutableLongStateOf(0L) }
    PinPad(title = "PIN required", message = message, onCancel = onCancel) { pin ->
        val t = now()
        when {
            t < lockedUntil -> message = "Too many attempts. Try again in 30 seconds."
            verifyPin(pin, pinHash) -> { failures = 0; onSuccess() }
            else -> {
                failures++
                if (failures >= MAX_ATTEMPTS) {
                    failures = 0
                    lockedUntil = t + LOCK_MS
                    message = "Too many attempts. Try again in 30 seconds."
                } else message = "Wrong PIN. Try again."
            }
        }
    }
}

@Composable
fun PinSetScreen(onSet: (String) -> Unit, onCancel: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("Choose a 4-digit PIN") }
    PinPad(title = "Set a PIN", message = message, onCancel = onCancel) { pin ->
        val f = first
        when {
            f == null -> { first = pin; message = "Enter the PIN again" }
            f == pin -> onSet(hashPin(pin))
            else -> { first = null; message = "PINs did not match. Choose a 4-digit PIN" }
        }
    }
}

/** On-screen number pad; calls [onComplete] each time 4 digits have been entered, then clears. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun PinPad(title: String, message: String, onCancel: () -> Unit, onComplete: (String) -> Unit) {
    var digits by remember { mutableStateOf("") }
    val firstKey = remember { FocusRequester() }
    fun press(d: Char) {
        val next = digits + d
        if (next.length == 4) { digits = ""; onComplete(next) } else digits = next
    }
    Box(Modifier.fillMaxSize().background(AmiroColors.Background).onBackKey(onCancel), contentAlignment = Alignment.Center) {
        Column(
            Modifier.focusProperties { exit = { FocusRequester.Cancel } }.focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = AmiroColors.TextPrimary)
            Text(message, style = MaterialTheme.typography.titleMedium, color = AmiroColors.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(4) { i ->
                    Box(Modifier.size(18.dp).background(if (i < digits.length) AmiroColors.Accent else AmiroColors.SurfaceHigh, CircleShape))
                }
            }
            val rows = listOf("123", "456", "789")
            rows.forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    r.forEach { d ->
                        Button(onClick = { press(d) }, modifier = Modifier.size(88.dp, 64.dp).testTag("pin:$d").let { if (d == '1') it.focusRequester(firstKey) else it }) {
                            Text(d.toString(), style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onCancel, modifier = Modifier.size(88.dp, 64.dp).testTag("pin:cancel")) { Text("Cancel") }
                Button(onClick = { press('0') }, modifier = Modifier.size(88.dp, 64.dp).testTag("pin:0")) { Text("0", style = MaterialTheme.typography.titleLarge) }
                Button(onClick = { digits = digits.dropLast(1) }, modifier = Modifier.size(88.dp, 64.dp).testTag("pin:del")) { Text("Delete") }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { firstKey.requestFocus() } }
}
