package tv.amiro.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import tv.amiro.app.filters.FilterUpdateWorker
import tv.amiro.app.live.LocalLive
import tv.amiro.app.ui.AppContent
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.theme.AmiroTheme
import tv.amiro.app.update.Updater
import tv.amiro.core.update.ReleaseInfo
import tv.amiro.core.update.shouldCheck

class MainActivity : ComponentActivity() {
    private val navigator = Navigator()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = (application as AmiroApp).repository
        val live = (application as AmiroApp).live
        val updater = Updater(this)
        setContent {
            AmiroTheme {
                val state by repository.state.collectAsState()
                var pendingUpdate by remember { mutableStateOf<ReleaseInfo?>(null) }
                val scope = rememberCoroutineScope()

                fun checkForUpdate(manual: Boolean) = scope.launch {
                    val info = updater.check()
                    repository.update { it.copy(settings = it.settings.copy(lastUpdateCheckAt = System.currentTimeMillis())) }
                    if (info != null) pendingUpdate = info
                    else if (manual) toast("Amiro TV is up to date.")
                }

                LaunchedEffect(Unit) {
                    if (shouldCheck(System.currentTimeMillis(), state.settings.lastUpdateCheckAt)) checkForUpdate(manual = false)
                }

                CompositionLocalProvider(LocalLive provides live) { AppContent(
                    state = state,
                    nav = navigator,
                    onUpdate = repository::update,
                    onExit = { finish() },
                    versionName = BuildConfig.VERSION_NAME,
                    onUpdateFilters = {
                        FilterUpdateWorker.runNow(this)
                        toast("Updating ad-block lists…")
                    },
                    onCheckUpdate = { checkForUpdate(manual = true) },
                    pendingUpdate = pendingUpdate,
                    onInstallUpdate = { info ->
                        pendingUpdate = null
                        if (!updater.needsInstallPermission()) {
                            toast("Downloading Amiro TV ${info.version}…")
                            scope.launch {
                                runCatching { updater.downloadAndInstall(info) {} }
                                    .onFailure { toast("Update failed: ${it.message}") }
                            }
                        } else {
                            toast("Allow Amiro TV to install apps, then choose Check for updates in Settings.")
                        }
                    },
                    onDismissUpdate = { pendingUpdate = null },
                ) }
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
