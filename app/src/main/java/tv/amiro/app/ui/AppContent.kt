package tv.amiro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.tv.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import tv.amiro.app.live.LocalLive
import tv.amiro.app.ui.browser.BrowserScreen
import tv.amiro.app.ui.live.LiveChannelsScreen
import tv.amiro.app.ui.live.LiveGroupsScreen
import tv.amiro.app.ui.live.PlayerScreen
import tv.amiro.app.ui.home.DialogAction
import tv.amiro.app.ui.home.HomeScreen
import tv.amiro.app.ui.home.TvDialog
import tv.amiro.app.ui.pin.PinGateScreen
import tv.amiro.app.ui.pin.SetPinScreen
import tv.amiro.app.ui.settings.SettingsScreen
import tv.amiro.app.ui.site.EditSiteScreen
import tv.amiro.core.model.AppState
import tv.amiro.core.update.ReleaseInfo

/** Routes the current [Screen] to its composable. */
@Composable
fun AppContent(
    state: AppState,
    nav: Navigator,
    onUpdate: ((AppState) -> AppState) -> Unit,
    onExit: () -> Unit,
    versionName: String = "",
    onUpdateFilters: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    pendingUpdate: ReleaseInfo? = null,
    onInstallUpdate: (ReleaseInfo) -> Unit = {},
    onDismissUpdate: () -> Unit = {},
) {
    val screen by nav.current.collectAsState()
    val live = LocalLive.current
    LaunchedEffect(live, state.live.enabledPlaylists) { live?.ensure(state.live.enabledPlaylists) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val s = screen) {
            Screen.Home -> HomeScreen(state, nav, onUpdate, onExit)
            is Screen.Browser -> BrowserScreen(s, state, nav, onUpdate)
            is Screen.EditSite -> EditSiteScreen(s.siteId, state, nav, onUpdate)
            Screen.Settings -> SettingsScreen(state, nav, onUpdate, versionName, onUpdateFilters, onCheckUpdate)
            is Screen.PinGate -> PinGateScreen(s.next, state, nav)
            Screen.SetPin -> SetPinScreen(nav, onUpdate)
            is Screen.LivePlayer -> PlayerScreen(s, state, nav, onUpdate)
            is Screen.LiveChannels -> LiveChannelsScreen(s, state, nav)
            is Screen.LiveGroups -> LiveGroupsScreen(s, state, nav, onUpdate)
        }
    }
    if (pendingUpdate != null && screen == Screen.Home) {
        TvDialog(
            title = "Amiro TV ${pendingUpdate.version} is available.",
            message = pendingUpdate.notes.take(400).ifBlank { null },
            actions = listOf(
                DialogAction("Install now", tag = "update:install") { onInstallUpdate(pendingUpdate) },
                DialogAction("Later", tag = "update:later") { onDismissUpdate() },
            ),
            onDismiss = onDismissUpdate,
        )
    }
}
