package tv.amiro.app.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.tv.material3.ButtonColors
import androidx.tv.material3.ButtonDefaults

/**
 * The TV component library reacts only to the remote. This adds finger taps and long-presses so the same
 * screens work on a tablet or phone; on the TV it changes nothing.
 */
fun Modifier.touchable(onClick: () -> Unit, onLongClick: (() -> Unit)? = null): Modifier = composed {
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLongClick)
    pointerInput(Unit) {
        detectTapGestures(
            onTap = { click() },
            onLongPress = { (long ?: click)() },
        )
    }
}

/** TV Button that also answers touch. */
@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: ButtonColors = ButtonDefaults.colors(),
    content: @Composable RowScope.() -> Unit,
) = androidx.tv.material3.Button(onClick = onClick, modifier = modifier.touchable(onClick), colors = colors, content = content)

/** TV OutlinedButton that also answers touch. */
@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = androidx.tv.material3.OutlinedButton(onClick = onClick, modifier = modifier.touchable(onClick), content = content)
