package tv.amiro.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import tv.amiro.app.browser.FilterProvider
import tv.amiro.app.data.AppRepository
import tv.amiro.app.filters.FilterUpdateWorker
import java.io.File

class AmiroApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var repository: AppRepository
        private set

    private val _status = MutableStateFlow<String?>(null)
    /** Short message shown on the Settings screen (filter refresh / update check results). */
    val statusMessage: StateFlow<String?> = _status

    override fun onCreate() {
        super.onCreate()
        repository = AppRepository(File(filesDir, "state.json"), appScope)
        FilterProvider.init(this, appScope)
        FilterUpdateWorker.schedule(this)
    }

    fun setStatus(message: String?) { _status.value = message }

    fun refreshFilters() {
        setStatus("Updating ad-blocking lists…")
        FilterUpdateWorker.runNow(this)
    }
    fun checkForUpdatesNow() { _status.value = "Checking for updates…" }
}
