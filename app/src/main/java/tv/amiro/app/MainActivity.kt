package tv.amiro.app

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import tv.amiro.app.browser.BrowserScreen
import tv.amiro.app.browser.KeyRouter
import tv.amiro.app.ui.AmiroRoot
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.RootServices
import tv.amiro.core.model.Site
import tv.amiro.core.net.hostOf

class MainActivity : ComponentActivity() {
    private val navigator = Navigator()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val app = application as AmiroApp
        val repo = app.repository
        setContent {
            AmiroRoot(
                repository = repo,
                navigator = navigator,
                onExit = { finish() },
                versionName = BuildConfig.VERSION_NAME,
                services = RootServices(
                    browser = { screen ->
                        val state by repo.state.collectAsState()
                        val site = state.sites.firstOrNull { it.id == screen.siteId }
                            ?: Site(screen.siteId, hostOf(screen.url) ?: screen.url, screen.url)
                        BrowserScreen(site = site, startUrl = screen.url, state = state, update = repo::update, onLeave = { navigator.back() })
                    },
                    refreshFilters = app::refreshFilters,
                    checkForUpdates = app::checkForUpdatesNow,
                    settingsStatus = { app.statusMessage.collectAsState().value },
                    updateOffer = app.updateOffer,
                    installUpdate = app::installUpdate,
                    dismissUpdate = app::dismissUpdate,
                ),
            )
        }
    }

    override fun onResume() {
        super.onResume()
        (application as AmiroApp).checkForUpdatesIfDue()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = KeyRouter.dispatch(event) || super.dispatchKeyEvent(event)
}
