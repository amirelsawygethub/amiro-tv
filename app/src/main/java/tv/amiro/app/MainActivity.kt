package tv.amiro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.app.ui.home.HomeScreen
import tv.amiro.app.ui.theme.AmiroTheme

class MainActivity : ComponentActivity() {
    private val navigator = Navigator()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = (application as AmiroApp).repository
        setContent {
            AmiroTheme {
                val screen by navigator.current.collectAsState()
                val state by repository.state.collectAsState()
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    when (screen) {
                        Screen.Home -> HomeScreen(
                            state = state,
                            nav = navigator,
                            onUpdate = repository::update,
                            onExit = { finish() },
                        )
                        else -> Placeholder(screen.toString())
                    }
                }
            }
        }
    }

    @Composable
    private fun Placeholder(name: String) {
        BackHandler { navigator.back() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(name, color = MaterialTheme.colorScheme.onBackground, fontSize = 28.sp)
        }
    }
}
