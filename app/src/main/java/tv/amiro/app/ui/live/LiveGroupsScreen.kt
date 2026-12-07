package tv.amiro.app.ui.live

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import tv.amiro.app.live.rememberLiveLoads
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.core.live.LivePresets
import tv.amiro.core.live.groupsFor
import tv.amiro.core.live.toggleGroup
import tv.amiro.core.model.AppState

/** Chooses which groups (countries, for Free-TV) of a playlist appear on Home. */
@Composable
fun LiveGroupsScreen(
    screen: Screen.LiveGroups,
    state: AppState,
    nav: Navigator,
    onUpdate: ((AppState) -> AppState) -> Unit,
) {
    BackHandler { nav.back() }
    val loads by rememberLiveLoads()
    val preset = LivePresets.byId(screen.playlistId) ?: return
    val channels = loads[preset.id]?.channels.orEmpty()
    val counts = remember(channels) { channels.groupingBy { it.group ?: "Other" }.eachCount().toSortedMap() }
    val shown = state.live.groupsFor(preset)
    val first = remember { FocusRequester() }
    LaunchedEffect(counts.isNotEmpty()) { if (counts.isNotEmpty()) { awaitFrame(); runCatching { first.requestFocus() } } }

    Column(Modifier.fillMaxSize().padding(horizontal = 96.dp, vertical = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("${preset.name}: groups shown on Home", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(
            if (counts.isEmpty()) "The list has not loaded yet. Go back, wait a moment and try again." else "OK turns a group on or off.",
            color = Color(0xFFB8C2CC), fontSize = 18.sp,
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(260.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(counts.entries.toList(), key = { _, e -> e.key }) { i, (group, n) ->
                val on = shown == null || group in shown
                OutlinedButton(
                    onClick = { onUpdate { it.toggleGroup(preset, group) } },
                    modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).testTag("live:group:$group"),
                ) { Text("${if (on) "✓" else "  "}  $group ($n)", maxLines = 1) }
            }
        }
    }
}
