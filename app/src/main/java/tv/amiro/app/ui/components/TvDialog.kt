package tv.amiro.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import tv.amiro.app.ui.theme.AmiroColors

data class DialogOption(val label: String, val danger: Boolean = false, val onSelect: () -> Unit)

/**
 * Full-screen in-window dialog. The first option takes focus; Back (or the "dismiss" callback) closes it.
 * Rendered in the same window so remote focus can never escape to the screen behind.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun TvDialog(title: String, message: String? = null, options: List<DialogOption>, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .onBackKey(onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(520.dp)
                .background(AmiroColors.Surface, RoundedCornerShape(16.dp))
                .padding(32.dp)
                // Focus can never leave the dialog for the screen behind it.
                .focusProperties { exit = { FocusRequester.Cancel } }
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = AmiroColors.TextPrimary)
            if (message != null) Text(message, style = MaterialTheme.typography.bodyLarge, color = AmiroColors.TextSecondary)
            options.forEachIndexed { i, o ->
                Button(
                    onClick = o.onSelect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog:${o.label}")
                        .let { if (i == 0) it.focusRequester(first) else it },
                    colors = if (o.danger) ButtonDefaults.colors(focusedContainerColor = AmiroColors.Danger) else ButtonDefaults.colors(),
                ) { Text(o.label) }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}
