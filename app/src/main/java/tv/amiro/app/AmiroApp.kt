package tv.amiro.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import tv.amiro.app.data.AppRepository
import tv.amiro.app.filters.FilterProvider
import java.io.File

class AmiroApp : Application() {
    val appScope = CoroutineScope(SupervisorJob())
    lateinit var repository: AppRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = AppRepository(File(filesDir, "state.json"), appScope)
        FilterProvider.init(this)
        tv.amiro.app.filters.FilterUpdateWorker.schedule(this)
    }
}
