package tv.amiro.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tv.amiro.app.ui.components.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import tv.amiro.app.ui.components.DialogOption
import tv.amiro.app.ui.components.TvDialog
import tv.amiro.app.ui.components.onBackKey
import tv.amiro.app.ui.components.onKeyUp
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.core.library.featured
import tv.amiro.core.library.moveSite
import tv.amiro.core.library.removeFromContinueWatching
import tv.amiro.core.library.removeFromMyList
import tv.amiro.core.library.removeSite
import tv.amiro.core.model.AppState
import tv.amiro.core.model.Site
import tv.amiro.core.model.WatchEntry

class HomeActions(
    val openSite: (Site) -> Unit,
    val openEntry: (WatchEntry) -> Unit,
    val addSite: () -> Unit,
    val editSite: (Site) -> Unit,
    val openSettings: () -> Unit,
    val update: ((AppState) -> AppState) -> Unit,
    val exit: () -> Unit,
    /** Runs the action, asking for the PIN first when one is set. */
    val guard: (() -> Unit) -> Unit = { it() },
)

private sealed interface HomeDialog {
    data class SiteOptions(val site: Site) : HomeDialog
    data class ConfirmRemoveSite(val site: Site) : HomeDialog
    data class EntryOptions(val entry: WatchEntry, val row: Row) : HomeDialog
    data object Exit : HomeDialog
}

private enum class Row(val prefix: String) { CONTINUE("cw"), MY_LIST("ml") }

private const val ADD_SITE_KEY = "add-site"
private const val RESUME_KEY = "hero:resume"

private fun siteKey(id: String) = "site:$id"
private fun entryKey(row: Row, url: String) = "entry:${row.prefix}:$url"

@Composable
fun HomeScreen(
    state: AppState,
    actions: HomeActions,
    /** Survives leaving and re-entering Home, so focus returns to the tile last used. */
    focusMemory: MutableState<String?> = remember { mutableStateOf(null) },
    /** True while a dialog owned by the caller (update offer, PIN pad) is on top of Home. */
    externalDialog: Boolean = false,
) {
    val featured = state.featured()
    var dialog by remember { mutableStateOf<HomeDialog?>(null) }
    var focusKey by focusMemory
    // Where focus returns when the open dialog closes; captured when it opens, before focus moves.
    var restoreKey by remember { mutableStateOf<String?>(null) }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun req(key: String) = requesters.getOrPut(key) { FocusRequester() }

    val validKeys = buildSet {
        if (featured != null) add(RESUME_KEY)
        state.continueWatching.forEach { add(entryKey(Row.CONTINUE, it.url)) }
        state.sites.forEach { add(siteKey(it.id)) }
        add(ADD_SITE_KEY)
        state.myList.forEach { add(entryKey(Row.MY_LIST, it.url)) }
        add("settings"); add("hero:open")
    }
    val defaultKey = if (featured != null) RESUME_KEY else state.sites.firstOrNull()?.let { siteKey(it.id) } ?: ADD_SITE_KEY
    val blocked = dialog != null || externalDialog

    LaunchedEffect(blocked, validKeys) {
        if (blocked) {
            if (restoreKey == null) restoreKey = focusKey ?: defaultKey
            return@LaunchedEffect
        }
        val target = restoreKey?.takeIf { it in validKeys } ?: focusKey?.takeIf { it in validKeys } ?: defaultKey
        restoreKey = null
        focusKey = target
        runCatching { req(target).requestFocus() }
    }

    fun Modifier.tracked(key: String) = this
        .focusRequester(req(key))
        .onFocusChanged { if (it.isFocused) focusKey = key }
        .focusProperties { canFocus = !blocked }
        .testTag(key)

    Box(Modifier.fillMaxSize().background(AmiroColors.Background)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .onBackKey { if (dialog == null) { restoreKey = focusKey; dialog = HomeDialog.Exit } },
        ) {
            TopBar(Modifier.padding(horizontal = 48.dp, vertical = 24.dp), settingsModifier = Modifier.tracked("settings")) {
                actions.guard(actions.openSettings)
            }
            if (featured != null) {
                HeroBanner(
                    entry = featured,
                    siteName = state.sites.firstOrNull { it.id == featured.siteId }?.name ?: "",
                    resumeModifier = Modifier.tracked(RESUME_KEY),
                    openSiteModifier = Modifier.tracked("hero:open"),
                    onResume = { actions.openEntry(featured) },
                    onOpenSite = { state.sites.firstOrNull { it.id == featured.siteId }?.let(actions.openSite) },
                )
            }
            if (state.continueWatching.isNotEmpty()) {
                RowTitle("Continue Watching")
                TileRow {
                    state.continueWatching.forEach { e ->
                        EntryTile(e, Modifier.tracked(entryKey(Row.CONTINUE, e.url)).onKeyUp(Key.Menu) {
                            run { restoreKey = focusKey; dialog = HomeDialog.EntryOptions(e, Row.CONTINUE) }
                        }, onClick = { actions.openEntry(e) }, onLongClick = { run { restoreKey = focusKey; dialog = HomeDialog.EntryOptions(e, Row.CONTINUE) } })
                    }
                }
            }
            RowTitle("Your Sites")
            TileRow {
                state.sites.forEach { s ->
                    SiteTile(s, Modifier.tracked(siteKey(s.id)).onKeyUp(Key.Menu) { run { restoreKey = focusKey; dialog = HomeDialog.SiteOptions(s) } },
                        onClick = { actions.openSite(s) }, onLongClick = { run { restoreKey = focusKey; dialog = HomeDialog.SiteOptions(s) } })
                }
                AddSiteTile(Modifier.tracked(ADD_SITE_KEY)) { actions.guard(actions.addSite) }
            }
            if (state.myList.isNotEmpty()) {
                RowTitle("My List")
                TileRow {
                    state.myList.forEach { e ->
                        EntryTile(e, Modifier.tracked(entryKey(Row.MY_LIST, e.url)).onKeyUp(Key.Menu) {
                            run { restoreKey = focusKey; dialog = HomeDialog.EntryOptions(e, Row.MY_LIST) }
                        }, onClick = { actions.openEntry(e) }, onLongClick = { run { restoreKey = focusKey; dialog = HomeDialog.EntryOptions(e, Row.MY_LIST) } })
                    }
                }
            }
            Spacer(Modifier.height(48.dp))
        }

        when (val d = dialog) {
            null -> Unit
            is HomeDialog.SiteOptions -> {
                TvDialog(
                    title = d.site.name,
                    options = listOf(
                        DialogOption("Edit") { dialog = null; actions.guard { actions.editSite(d.site) } },
                        DialogOption("Move left") { dialog = null; actions.guard { actions.update { it.moveSite(d.site.id, -1) } } },
                        DialogOption("Move right") { dialog = null; actions.guard { actions.update { it.moveSite(d.site.id, 1) } } },
                        DialogOption("Remove", danger = true) { dialog = HomeDialog.ConfirmRemoveSite(d.site) },
                    ),
                    onDismiss = { dialog = null },
                )
            }
            is HomeDialog.ConfirmRemoveSite -> TvDialog(
                title = "Remove ${d.site.name}?",
                message = "Its Continue Watching and My List items will be removed too.",
                options = listOf(
                    DialogOption("Remove", danger = true) {
                        actions.guard {
                            restoreKey = neighbourSiteKey(state.sites, d.site.id)
                            actions.update { it.removeSite(d.site.id) }
                        }
                        dialog = null
                    },
                    DialogOption("Cancel") { dialog = null },
                ),
                onDismiss = { dialog = null },
            )
            is HomeDialog.EntryOptions -> TvDialog(
                title = d.entry.title,
                options = listOf(
                    DialogOption("Remove from row") {
                        val list = if (d.row == Row.CONTINUE) state.continueWatching else state.myList
                        restoreKey = neighbourEntryKey(list, d.row, d.entry.url)
                        actions.update {
                            if (d.row == Row.CONTINUE) it.removeFromContinueWatching(d.entry.url) else it.removeFromMyList(d.entry.url)
                        }
                        dialog = null
                    },
                    DialogOption("Cancel") { dialog = null },
                ),
                onDismiss = { dialog = null },
            )
            HomeDialog.Exit -> TvDialog(
                title = "Exit Amiro TV?",
                options = listOf(
                    DialogOption("Exit") { dialog = null; actions.exit() },
                    DialogOption("Cancel") { dialog = null },
                ),
                onDismiss = { dialog = null },
            )
        }
    }
}

private fun neighbourSiteKey(sites: List<Site>, removedId: String): String {
    val i = sites.indexOfFirst { it.id == removedId }
    val n = sites.getOrNull(i + 1) ?: sites.getOrNull(i - 1)
    return n?.let { siteKey(it.id) } ?: ADD_SITE_KEY
}

private fun neighbourEntryKey(list: List<WatchEntry>, row: Row, url: String): String? {
    val i = list.indexOfFirst { it.url == url }
    val n = list.getOrNull(i + 1) ?: list.getOrNull(i - 1)
    return n?.let { entryKey(row, it.url) }
}

@Composable
private fun TopBar(modifier: Modifier, settingsModifier: Modifier, onSettings: () -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("AMIRO", color = AmiroColors.Accent, fontWeight = FontWeight.Black, fontSize = 30.sp, letterSpacing = 4.sp)
        Text(" TV", color = AmiroColors.TextPrimary, fontWeight = FontWeight.Black, fontSize = 30.sp, letterSpacing = 4.sp)
        Spacer(Modifier.weight(1f))
        Button(onClick = onSettings, modifier = settingsModifier) { Text("Settings") }
    }
}

@Composable
private fun RowTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = AmiroColors.TextPrimary,
        modifier = Modifier.padding(start = 48.dp, top = 24.dp, bottom = 12.dp),
    )
}

@Composable
private fun TileRow(content: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(PaddingValues(horizontal = 48.dp, vertical = 12.dp)),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) { content() }
}
