package tv.amiro.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import tv.amiro.app.browser.FilterProvider
import tv.amiro.app.data.AppRepository
import kotlinx.coroutines.launch
import tv.amiro.app.filters.FilterUpdateWorker
import tv.amiro.app.update.Updater
import tv.amiro.core.update.ReleaseInfo
import tv.amiro.core.update.shouldCheck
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
    private val _updateOffer = MutableStateFlow<ReleaseInfo?>(null)
    val updateOffer: StateFlow<ReleaseInfo?> = _updateOffer
    private val updater by lazy { Updater(this, BuildConfig.RELEASES_API, BuildConfig.VERSION_NAME) }

    /** Daily automatic check (silent when up to date or offline). */
    fun checkForUpdatesIfDue() {
        if (!shouldCheck(System.currentTimeMillis(), repository.state.value.settings.lastUpdateCheckAt)) return
        appScope.launch {
            runCatching { updater.check() }.onSuccess { info ->
                repository.update { it.copy(settings = it.settings.copy(lastUpdateCheckAt = System.currentTimeMillis())) }
                _updateOffer.value = info
            }
        }
    }

    fun checkForUpdatesNow() {
        setStatus("Checking for updates…")
        appScope.launch {
            runCatching { updater.check() }
                .onSuccess { info ->
                    repository.update { it.copy(settings = it.settings.copy(lastUpdateCheckAt = System.currentTimeMillis())) }
                    _updateOffer.value = info
                    setStatus(if (info == null) "You have the latest version." else null)
                }
                .onFailure { setStatus("Could not check for updates. Check the internet connection.") }
        }
    }

    fun dismissUpdate() { _updateOffer.value = null }

    fun installUpdate(info: ReleaseInfo) {
        _updateOffer.value = null
        if (!updater.canInstall()) {
            if (updater.openInstallPermissionSettings()) {
                setStatus("Allow Amiro TV to install updates, then choose Check for updates again.")
            } else {
                setStatus("This TV has no screen to allow app installs. Install the update with Downloader instead (see the install guide).")
            }
            return
        }
        setStatus("Downloading Amiro TV ${info.version}…")
        appScope.launch {
            runCatching { updater.download(info) }
                .onSuccess { apk ->
                    if (updater.install(apk)) setStatus(null)
                    else setStatus("This TV could not open the installer. Install the update with Downloader instead.")
                }
                .onFailure { setStatus("The update could not be downloaded. Try again later.") }
        }
    }
}
