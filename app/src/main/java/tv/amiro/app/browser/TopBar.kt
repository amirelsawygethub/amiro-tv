package tv.amiro.app.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text

/** Thin bar over the page: Back, address, My List, Pointer and the blocked-ads shield. */
@Composable
fun TopBar(
    host: String,
    inMyList: Boolean,
    pointerMode: Boolean,
    blockedCount: Int,
    blockedRedirectHost: String?,
    backFocus: FocusRequester,
    onBack: () -> Unit,
    onToggleMyList: () -> Unit,
    onTogglePointer: () -> Unit,
    onAllowOnce: () -> Unit,
    onAlwaysAllow: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xE60B0F14)).padding(horizontal = 32.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(onClick = onBack, modifier = Modifier.focusRequester(backFocus).testTag("bar:back")) { Text("‹ Back") }
        Text(host, color = Color(0xFFB8C2CC), fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        if (blockedRedirectHost != null) {
            OutlinedButton(onClick = onAllowOnce, modifier = Modifier.testTag("bar:allowonce")) { Text("Allow $blockedRedirectHost once") }
            OutlinedButton(onClick = onAlwaysAllow, modifier = Modifier.testTag("bar:alwaysallow")) { Text("Always allow") }
        }
        OutlinedButton(onClick = onToggleMyList, modifier = Modifier.testTag("bar:mylist")) {
            Text(if (inMyList) "✓ In My List" else "+ My List")
        }
        OutlinedButton(onClick = onTogglePointer, modifier = Modifier.testTag("bar:pointer")) {
            Text(if (pointerMode) "Pointer: on" else "Pointer: off")
        }
        Text("🛡 $blockedCount", color = Color.White, fontSize = 18.sp, modifier = Modifier.testTag("bar:shield"))
    }
}
