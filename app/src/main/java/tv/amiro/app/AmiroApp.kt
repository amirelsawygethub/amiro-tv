package tv.amiro.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import tv.amiro.app.data.AppRepository
import tv.amiro.app.filters.FilterProvider
import tv.amiro.app.live.LiveRepository
import java.io.File

class AmiroApp : Application() {
    val appScope = CoroutineScope(SupervisorJob())
    lateinit var repository: AppRepository
        private set
    lateinit var live: LiveRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = AppRepository(File(filesDir, "state.json"), appScope)
        live = LiveRepository(File(filesDir, "live"), appScope)
        FilterProvider.init(this)
        tv.amiro.app.filters.FilterUpdateWorker.schedule(this)
    }
}
