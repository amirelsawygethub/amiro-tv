package tv.amiro.app.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import kotlinx.coroutines.android.awaitFrame
import tv.amiro.app.ui.theme.Background

/** Full-screen TV error panel shown instead of a blank or browser error page. Retry is focused. */
@Composable
fun ErrorPanel(error: ErrorInfo, onRetry: () -> Unit, onHome: () -> Unit) {
    val retry = remember { FocusRequester() }
    Column(
        Modifier.fillMaxSize().background(Background).padding(96.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Something went wrong", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        Text(error.message, color = Color(0xFFB8C2CC), fontSize = 22.sp, modifier = Modifier.padding(vertical = 24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = onRetry, modifier = Modifier.focusRequester(retry).testTag("error:retry")) { Text("Retry") }
            OutlinedButton(onClick = onHome, modifier = Modifier.testTag("error:home")) { Text("Home") }
        }
    }
    LaunchedEffect(error) { awaitFrame(); runCatching { retry.requestFocus() } }
}
