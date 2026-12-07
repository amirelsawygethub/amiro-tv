package tv.amiro.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import kotlinx.coroutines.android.awaitFrame
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.app.ui.home.DialogAction
import tv.amiro.app.ui.home.TvDialog
import tv.amiro.app.ui.site.label
import tv.amiro.app.ui.site.next
import tv.amiro.app.live.LocalLive
import tv.amiro.core.library.clearHistory
import tv.amiro.core.live.LivePresets
import tv.amiro.core.live.groupsFor
import tv.amiro.core.live.togglePlaylist
import tv.amiro.core.model.AppState
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(
    state: AppState,
    nav: Navigator,
    onUpdate: ((AppState) -> AppState) -> Unit,
    versionName: String,
    onUpdateFilters: () -> Unit,
    onCheckUpdate: () -> Unit,
) {
    BackHandler { nav.back() }
    var confirmClear by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { awaitFrame(); runCatching { first.requestFocus() } }
    val s = state.settings
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 96.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        OutlinedButton(
            onClick = { onUpdate { it.copy(settings = it.settings.copy(defaultBlockLevel = it.settings.defaultBlockLevel.next())) } },
            modifier = Modifier.focusRequester(first).testTag("settings:blocklevel"),
        ) { Text("Default ad blocking for new sites: ${s.defaultBlockLevel.label()}") }
        val updated = if (s.filtersUpdatedAt > 0) DateFormat.getDateInstance().format(Date(s.filtersUpdatedAt)) else "built-in lists"
        OutlinedButton(onClick = onUpdateFilters, modifier = Modifier.testTag("settings:filters")) {
            Text("Update ad-block lists now (last: $updated)")
        }
        OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.testTag("settings:history")) {
            Text("Clear watch history")
        }
        OutlinedButton(onClick = { nav.go(Screen.SetPin) }, modifier = Modifier.testTag("settings:pin")) {
            Text(if (s.pinHash == null) "Set PIN" else "Change PIN")
        }
        if (s.pinHash != null) {
            OutlinedButton(
                onClick = { onUpdate { it.copy(settings = it.settings.copy(pinHash = null)) } },
                modifier = Modifier.testTag("settings:pinoff"),
            ) { Text("Turn PIN off") }
        }
        Text("Live TV", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
        LivePresets.all.forEach { p ->
            val on = p.id in state.live.enabledPlaylists
            OutlinedButton(
                onClick = { onUpdate { it.togglePlaylist(p.id) } },
                modifier = Modifier.testTag("settings:live:${p.id}"),
            ) { Text("${p.name}: ${if (on) "On" else "Off"}${p.note?.let { "  ($it)" } ?: ""}") }
            if (on && p.defaultGroups != null) {
                val groups = state.live.groupsFor(p)?.sorted()?.joinToString(", ") ?: "all"
                OutlinedButton(
                    onClick = { nav.go(Screen.LiveGroups(p.id)) },
                    modifier = Modifier.testTag("settings:live:${p.id}:groups"),
                ) { Text("${p.name} countries shown: ${groups.ifEmpty { "none" }}", maxLines = 1) }
            }
        }
        val live = LocalLive.current
        if (live != null) {
            OutlinedButton(
                onClick = { live.refresh(state.live.enabledPlaylists) },
                modifier = Modifier.testTag("settings:live:refresh"),
            ) { Text("Reload channel lists now") }
        }
        OutlinedButton(onClick = onCheckUpdate, modifier = Modifier.testTag("settings:update")) { Text("Check for updates") }
        Text("Amiro TV $versionName. All data stays on this TV.", color = Color(0xFFB8C2CC), fontSize = 16.sp)
    }
    if (confirmClear) {
        TvDialog(
            title = "Clear watch history?",
            message = "Continue Watching will be emptied. My List is kept.",
            actions = listOf(
                DialogAction("Clear") { onUpdate { it.clearHistory() }; confirmClear = false },
                DialogAction("Cancel") { confirmClear = false },
            ),
            onDismiss = { confirmClear = false },
        )
    }
}
