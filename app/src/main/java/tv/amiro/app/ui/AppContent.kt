package tv.amiro.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import tv.amiro.app.ui.home.HomeScreen
import tv.amiro.app.ui.pin.PinGateScreen
import tv.amiro.app.ui.pin.SetPinScreen
import tv.amiro.app.ui.settings.SettingsScreen
import tv.amiro.app.ui.site.EditSiteScreen
import tv.amiro.core.model.AppState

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
    browser: @Composable (Screen.Browser) -> Unit = { Placeholder(it.toString(), nav) },
) {
    val screen by nav.current.collectAsState()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val s = screen) {
            Screen.Home -> HomeScreen(state, nav, onUpdate, onExit)
            is Screen.Browser -> browser(s)
            is Screen.EditSite -> EditSiteScreen(s.siteId, state, nav, onUpdate)
            Screen.Settings -> SettingsScreen(state, nav, onUpdate, versionName, onUpdateFilters, onCheckUpdate)
            is Screen.PinGate -> PinGateScreen(s.next, state, nav)
            Screen.SetPin -> SetPinScreen(nav, onUpdate)
        }
    }
}

@Composable
private fun Placeholder(name: String, nav: Navigator) {
    BackHandler { nav.back() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(name, color = MaterialTheme.colorScheme.onBackground, fontSize = 28.sp)
    }
}
