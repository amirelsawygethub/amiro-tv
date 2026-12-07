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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.android.awaitFrame
import tv.amiro.app.live.rememberLiveLoads
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.app.ui.home.Tile
import tv.amiro.core.live.LivePresets
import tv.amiro.core.live.visibleChannels
import tv.amiro.core.model.AppState

/** Every channel of one playlist as a grid, opened from the last tile of its Live TV row. */
@Composable
fun LiveChannelsScreen(screen: Screen.LiveChannels, state: AppState, nav: Navigator) {
    BackHandler { nav.back() }
    val loads by rememberLiveLoads()
    val preset = LivePresets.byId(screen.playlistId) ?: return
    val channels = remember(loads, state.live) { state.live.visibleChannels(preset, loads[preset.id]?.channels.orEmpty()) }
    val first = remember { FocusRequester() }
    LaunchedEffect(channels.isNotEmpty()) { if (channels.isNotEmpty()) { awaitFrame(); runCatching { first.requestFocus() } } }

    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 27.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("${preset.name}  ·  ${channels.size} channels", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        if (channels.isEmpty()) {
            Text("No channels to show. Check Live TV in Settings.", color = Color(0xFFB8C2CC), fontSize = 18.sp)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(240.dp),
            contentPadding = PaddingValues(vertical = 16.dp, horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.fillMaxSize().testTag("live:grid"),
        ) {
            itemsIndexed(channels, key = { i, c -> "$i:${c.url}" }) { i, c ->
                Tile(
                    title = c.name, imageUrl = c.logoUrl, tag = "live:grid:$i",
                    focusRequester = if (i == 0) first else remember { FocusRequester() },
                    onFocused = {},
                    onClick = { nav.go(Screen.LivePlayer(preset.id, c.url)) },
                    onOptions = null,
                    alwaysShowTitle = true,
                    logo = true,
                )
            }
        }
    }
}
