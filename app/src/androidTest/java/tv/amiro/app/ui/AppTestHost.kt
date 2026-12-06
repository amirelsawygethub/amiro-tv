package tv.amiro.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.core.model.AppState

@Composable
fun AppTestHost(state: MutableState<AppState>, nav: Navigator) {
    val current by state
    AmiroTheme {
        AppContent(state = current, nav = nav, onUpdate = { t -> state.value = t(state.value) }, onExit = {})
    }
}
