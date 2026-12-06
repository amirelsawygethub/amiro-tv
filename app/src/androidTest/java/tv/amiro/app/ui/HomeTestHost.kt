package tv.amiro.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import tv.amiro.app.ui.home.HomeScreen
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.model.AppState

@Composable
fun HomeTestHost(state: MutableState<AppState>, nav: Navigator, onExit: () -> Unit = {}) {
    val current by state
    AmiroTheme {
        HomeScreen(state = current, nav = nav, onUpdate = { t -> state.value = t(state.value) }, onExit = onExit)
    }
}
