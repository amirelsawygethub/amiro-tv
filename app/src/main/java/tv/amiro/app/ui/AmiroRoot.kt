package tv.amiro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.tv.material3.Text
import tv.amiro.app.data.AppRepository
import tv.amiro.app.ui.home.HomeActions
import tv.amiro.app.ui.home.HomeScreen
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.app.ui.theme.AmiroTheme

@Composable
fun AmiroRoot(repository: AppRepository, navigator: Navigator, onExit: () -> Unit) {
    val state by repository.state.collectAsState()
    val screen by navigator.current.collectAsState()
    val homeFocus = remember { mutableStateOf<String?>(null) }
    AmiroTheme {
        Box(Modifier.fillMaxSize().background(AmiroColors.Background)) {
            when (val s = screen) {
                Screen.Home -> HomeScreen(
                    state = state,
                    focusMemory = homeFocus,
                    actions = HomeActions(
                        openSite = { navigator.go(Screen.Browser(it.id, it.url)) },
                        openEntry = { navigator.go(Screen.Browser(it.siteId, it.url)) },
                        addSite = { navigator.go(Screen.EditSite(null)) },
                        editSite = { navigator.go(Screen.EditSite(it.id)) },
                        openSettings = { navigator.go(Screen.Settings) },
                        update = repository::update,
                        exit = onExit,
                    ),
                )
                else -> Text("Coming soon: $s")
            }
        }
    }
}
