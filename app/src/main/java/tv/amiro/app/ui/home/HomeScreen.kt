package tv.amiro.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.android.awaitFrame
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.app.live.LocalLive
import tv.amiro.app.live.rememberLiveLoads
import tv.amiro.core.library.featured
import tv.amiro.core.live.enabledPresets
import tv.amiro.core.live.visibleChannels
import tv.amiro.core.library.moveSite
import tv.amiro.core.library.removeSite
import tv.amiro.core.model.AppState
import tv.amiro.core.model.Site
import tv.amiro.core.model.WatchEntry

private const val ADD_KEY = "tile:add"
private fun siteKey(id: String) = "tile:site:$id"
private fun entryKey(row: String, url: String) = if (row == ROW_CONTINUE) "tile:entry:$url" else "tile:mylist:$url"
private const val ROW_CONTINUE = "continue"
private const val ROW_MYLIST = "mylist"
private const val HERO_RESUME = "hero:resume"
private const val LIVE_ROW_MAX = 30
private fun liveKey(playlistId: String, url: String) = "tile:live:$playlistId:$url"

private sealed interface Options {
    data class ForSite(val site: Site) : Options
    data class ForEntry(val row: String, val entry: WatchEntry) : Options
}

@Composable
fun HomeScreen(
    state: AppState,
    nav: Navigator,
    onUpdate: ((AppState) -> AppState) -> Unit,
    onExit: () -> Unit = {},
) {
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = requesters.getOrPut(key) { FocusRequester() }

    val featured = state.featured()
    val liveLoads by rememberLiveLoads()
    val siteKeys = state.sites.map { siteKey(it.id) } + ADD_KEY
    val initialKey = if (featured != null) HERO_RESUME else siteKeys.first()

    var lastFocused by remember { mutableStateOf(initialKey) }
    var pendingFocus by remember { mutableStateOf<String?>(initialKey) }
    var options by remember { mutableStateOf<Options?>(null) }
    var confirmRemove by remember { mutableStateOf<Options?>(null) }
    var showExit by remember { mutableStateOf(false) }

    BackHandler(enabled = options == null && confirmRemove == null && !showExit) { showExit = true }

    LaunchedEffect(pendingFocus, state) {
        val key = pendingFocus ?: return@LaunchedEffect
        awaitFrame()
        val target = if (requesters.containsKey(key)) key else siteKeys.first()
        runCatching { req(target).requestFocus() }
        pendingFocus = null
    }

    fun closeDialogs(focusKey: String = lastFocused) {
        options = null
        confirmRemove = null
        showExit = false
        pendingFocus = focusKey
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(start = 48.dp, end = 48.dp, top = 27.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("AMIRO", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Text(" TV", color = MaterialTheme.colorScheme.primary, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.weight(1f))
            Button(onClick = { nav.goGuarded(Screen.Settings, state.settings.pinHash) }, modifier = Modifier.testTag("home:settings")) { Text("Settings") }
        }

        if (featured != null) {
            val site = state.sites.firstOrNull { it.id == featured.siteId }
            HeroBanner(
                entry = featured,
                siteName = site?.name,
                resumeRequester = req(HERO_RESUME),
                onFocused = { lastFocused = HERO_RESUME },
                onResume = { nav.go(Screen.Browser(featured.siteId, featured.url)) },
                onOpenSite = site?.let { s -> { nav.go(Screen.Browser(s.id, s.url)) } },
            )
        }

        if (state.continueWatching.isNotEmpty()) {
            TileRow("Continue Watching") {
                state.continueWatching.forEach { e ->
                    val key = entryKey(ROW_CONTINUE, e.url)
                    Tile(
                        title = e.title, imageUrl = e.imageUrl, tag = key, focusRequester = req(key),
                        onFocused = { lastFocused = key },
                        onClick = { nav.go(Screen.Browser(e.siteId, e.url)) },
                        onOptions = { options = Options.ForEntry(ROW_CONTINUE, e) },
                        alwaysShowTitle = false,
                    )
                }
            }
        }

        if (LocalLive.current != null) {
            state.live.enabledPresets().forEach { preset ->
                val load = liveLoads[preset.id]
                val channels = state.live.visibleChannels(preset, load?.channels.orEmpty())
                TileRow("Live TV · ${preset.name}") {
                    if (channels.isEmpty()) {
                        val msg = when {
                            load == null || load.loading -> "Loading channels…"
                            load.error != null -> "Could not load this list. Check the internet connection; it retries next time you open Amiro TV."
                            else -> "No channels in the chosen groups. Change them in Settings."
                        }
                        Text(msg, color = Color(0xFFB8C2CC), fontSize = 16.sp, modifier = Modifier.testTag("live:row:${preset.id}:status"))
                    }
                    // Last channel watched goes first, then the list order.
                    val ordered = channels.sortedByDescending { preset.id == state.live.lastPlaylist && it.url == state.live.lastChannelUrl }
                    ordered.take(LIVE_ROW_MAX).forEach { c ->
                        val key = liveKey(preset.id, c.url)
                        Tile(
                            title = c.name, imageUrl = c.logoUrl, tag = key, focusRequester = req(key),
                            onFocused = { lastFocused = key },
                            onClick = { nav.go(Screen.LivePlayer(preset.id, c.url)) },
                            onOptions = null,
                            alwaysShowTitle = true,
                            logo = true,
                        )
                    }
                    if (channels.size > LIVE_ROW_MAX) {
                        val key = "tile:live:${preset.id}:all"
                        Tile(
                            title = "All ${channels.size} channels", imageUrl = null, tag = key, focusRequester = req(key),
                            onFocused = { lastFocused = key },
                            onClick = { nav.go(Screen.LiveChannels(preset.id)) },
                            onOptions = null,
                            alwaysShowTitle = true,
                        )
                    }
                }
            }
        }

        TileRow("Your Sites") {
            state.sites.forEach { s ->
                val key = siteKey(s.id)
                Tile(
                    title = s.name, imageUrl = s.logoUrl, tag = key, focusRequester = req(key),
                    onFocused = { lastFocused = key },
                    onClick = { nav.go(Screen.Browser(s.id, s.url)) },
                    onOptions = {
                        if (nav.isUnlocked(state.settings.pinHash)) options = Options.ForSite(s)
                        else nav.go(Screen.PinGate(Screen.Home))
                    },
                    alwaysShowTitle = true,
                )
            }
            Tile(
                title = "+ Add site", imageUrl = null, tag = ADD_KEY, focusRequester = req(ADD_KEY),
                onFocused = { lastFocused = ADD_KEY },
                onClick = { nav.goGuarded(Screen.EditSite(null), state.settings.pinHash) },
                onOptions = null,
                alwaysShowTitle = true,
            )
        }

        if (state.myList.isNotEmpty()) {
            TileRow("My List") {
                state.myList.forEach { e ->
                    val key = entryKey(ROW_MYLIST, e.url)
                    Tile(
                        title = e.title, imageUrl = e.imageUrl, tag = key, focusRequester = req(key),
                        onFocused = { lastFocused = key },
                        onClick = { nav.go(Screen.Browser(e.siteId, e.url)) },
                        onOptions = { options = Options.ForEntry(ROW_MYLIST, e) },
                        alwaysShowTitle = false,
                    )
                }
            }
        }
    }

    when (val o = options) {
        is Options.ForSite -> TvDialog(
            title = o.site.name,
            vertical = true,
            actions = listOf(
                DialogAction("Edit") { options = null; nav.goGuarded(Screen.EditSite(o.site.id), state.settings.pinHash) },
                DialogAction("Move left") { onUpdate { it.moveSite(o.site.id, -1) }; closeDialogs(siteKey(o.site.id)) },
                DialogAction("Move right") { onUpdate { it.moveSite(o.site.id, 1) }; closeDialogs(siteKey(o.site.id)) },
                DialogAction("Remove") { options = null; confirmRemove = o },
            ),
            onDismiss = { closeDialogs() },
        )
        is Options.ForEntry -> TvDialog(
            title = o.entry.title,
            vertical = true,
            actions = listOf(DialogAction("Remove from row") { options = null; confirmRemove = o }),
            onDismiss = { closeDialogs() },
        )
        null -> Unit
    }

    when (val c = confirmRemove) {
        is Options.ForSite -> TvDialog(
            title = "Remove ${c.site.name}?",
            message = "Its Continue Watching and My List items are removed too.",
            actions = listOf(
                DialogAction("Yes, remove") {
                    val key = siteKey(c.site.id)
                    val next = neighbour(state.sites.map { siteKey(it.id) }, key) ?: ADD_KEY
                    onUpdate { it.removeSite(c.site.id) }
                    closeDialogs(next)
                },
                DialogAction("Cancel") { closeDialogs() },
            ),
            onDismiss = { closeDialogs() },
        )
        is Options.ForEntry -> TvDialog(
            title = "Remove \"${c.entry.title}\"?",
            actions = listOf(
                DialogAction("Yes, remove") {
                    val rowEntries = if (c.row == ROW_CONTINUE) state.continueWatching else state.myList
                    val keys = rowEntries.map { entryKey(c.row, it.url) }
                    val next = neighbour(keys, entryKey(c.row, c.entry.url)) ?: siteKeys.first()
                    onUpdate { s ->
                        if (c.row == ROW_CONTINUE) s.copy(continueWatching = s.continueWatching.filter { it.url != c.entry.url })
                        else s.copy(myList = s.myList.filter { it.url != c.entry.url })
                    }
                    closeDialogs(next)
                },
                DialogAction("Cancel") { closeDialogs() },
            ),
            onDismiss = { closeDialogs() },
        )
        null -> Unit
    }

    if (showExit) ExitDialog(onExit = onExit, onDismiss = { closeDialogs() })
}

/** The right neighbour of [key] in [keys], else the left one, else null. */
internal fun neighbour(keys: List<String>, key: String): String? {
    val i = keys.indexOf(key)
    if (i < 0) return null
    return keys.getOrNull(i + 1) ?: keys.getOrNull(i - 1)
}

@Composable
private fun TileRow(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 12.dp, horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) { content() }
    }
}

@Composable
private fun HeroBanner(
    entry: WatchEntry,
    siteName: String?,
    resumeRequester: FocusRequester,
    onFocused: () -> Unit,
    onResume: () -> Unit,
    onOpenSite: (() -> Unit)?,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(300.dp)
            .background(MaterialTheme.colorScheme.surface, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
    ) {
        if (entry.imageUrl != null) {
            coil.compose.AsyncImage(
                model = entry.imageUrl,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.45f,
            )
        }
        Column(
            Modifier.align(Alignment.BottomStart).padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (siteName != null) Text(siteName.uppercase(), color = MaterialTheme.colorScheme.primary, fontSize = 16.sp)
            Text(entry.title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .testTag(HERO_RESUME)
                        .focusRequester(resumeRequester)
                        .onFocusChanged { if (it.isFocused) onFocused() },
                ) { Text("Resume") }
                if (onOpenSite != null) {
                    Button(onClick = onOpenSite, modifier = Modifier.testTag("hero:site")) { Text("Open site") }
                }
            }
        }
    }
}
