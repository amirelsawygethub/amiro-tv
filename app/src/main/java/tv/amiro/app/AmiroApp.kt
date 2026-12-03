package tv.amiro.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import tv.amiro.app.browser.FilterProvider
import tv.amiro.app.data.AppRepository
import java.io.File

class AmiroApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var repository: AppRepository
        private set

    internal val _status = MutableStateFlow<String?>(null)
    /** Short message shown on the Settings screen (filter refresh / update check results). */
    val statusMessage: StateFlow<String?> = _status

    override fun onCreate() {
        super.onCreate()
        repository = AppRepository(File(filesDir, "state.json"), appScope)
        FilterProvider.init(this, appScope)
    }

    fun refreshFilters() { _status.value = "Updating ad-blocking lists…" }
    fun checkForUpdatesNow() { _status.value = "Checking for updates…" }
}
