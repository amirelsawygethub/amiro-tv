package tv.amiro.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import kotlinx.coroutines.android.awaitFrame
import tv.amiro.app.ui.theme.Surface

data class DialogAction(val label: String, val tag: String? = null, val onClick: () -> Unit)

/** A TV dialog: title, optional message, and a row or column of buttons; the first button is focused. Back dismisses. */
@Composable
fun TvDialog(
    title: String,
    message: String? = null,
    actions: List<DialogAction>,
    vertical: Boolean = false,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        val first = remember { FocusRequester() }
        Column(
            Modifier
                .width(520.dp)
                .background(Surface, RoundedCornerShape(12.dp))
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            if (message != null) Text(message, color = Color(0xFFB8C2CC), fontSize = 18.sp)
            val buttons: @Composable () -> Unit = {
                actions.forEachIndexed { i, a ->
                    var m: Modifier = Modifier
                    if (i == 0) m = m.focusRequester(first)
                    if (a.tag != null) m = m.testTag(a.tag)
                    Button(onClick = a.onClick, modifier = m) { Text(a.label) }
                }
            }
            if (vertical) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
            else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { buttons() }
        }
        LaunchedEffect(Unit) {
            awaitFrame()
            runCatching { first.requestFocus() }
        }
    }
}

@Composable
fun ExitDialog(onExit: () -> Unit, onDismiss: () -> Unit) = TvDialog(
    title = "Exit Amiro TV?",
    actions = listOf(
        DialogAction("OK", tag = "exit:ok", onClick = onExit),
        DialogAction("Cancel", tag = "exit:cancel", onClick = onDismiss),
    ),
    onDismiss = onDismiss,
)
