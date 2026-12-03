package tv.amiro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.tv.material3.Text
import tv.amiro.app.data.AppRepository
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.app.ui.theme.AmiroTheme

@Composable
fun AmiroRoot(repository: AppRepository, navigator: Navigator, onExit: () -> Unit) {
    val state by repository.state.collectAsState()
    val screen by navigator.current.collectAsState()
    AmiroTheme {
        Box(Modifier.fillMaxSize().background(AmiroColors.Background)) {
            when (screen) {
                else -> Text("Amiro TV (${state.sites.size} sites)")
            }
        }
    }
}
