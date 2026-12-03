package tv.amiro.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type

/** Consumes both halves of a key press and acts on key-up, so the Activity never sees a half press. */
fun Modifier.onKeyUp(keys: List<Key>, action: () -> Unit): Modifier = onKeyEvent { e ->
    if (e.key !in keys) return@onKeyEvent false
    if (e.type == KeyEventType.KeyUp) action()
    true
}

fun Modifier.onBackKey(action: () -> Unit): Modifier = onKeyUp(listOf(Key.Back, Key.Escape), action)

fun Modifier.onKeyUp(key: Key, action: () -> Unit): Modifier = onKeyUp(listOf(key), action)
