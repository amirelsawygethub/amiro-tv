package tv.amiro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import tv.amiro.app.ui.AmiroRoot
import tv.amiro.app.ui.Navigator

class MainActivity : ComponentActivity() {
    private val navigator = Navigator()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as AmiroApp
        setContent { AmiroRoot(app.repository, navigator, onExit = { finish() }, versionName = BuildConfig.VERSION_NAME) }
    }
}
