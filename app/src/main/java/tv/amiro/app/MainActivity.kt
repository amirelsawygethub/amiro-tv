package tv.amiro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import tv.amiro.app.ui.AppContent
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.theme.AmiroTheme

class MainActivity : ComponentActivity() {
    private val navigator = Navigator()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = (application as AmiroApp).repository
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        setContent {
            AmiroTheme {
                val state by repository.state.collectAsState()
                AppContent(
                    state = state,
                    nav = navigator,
                    onUpdate = repository::update,
                    onExit = { finish() },
                    versionName = versionName,
                    onUpdateFilters = {
                        tv.amiro.app.filters.FilterUpdateWorker.runNow(this)
                        android.widget.Toast.makeText(this, "Updating ad-block lists…", android.widget.Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }
}
