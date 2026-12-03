package tv.amiro.app.filters

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tv.amiro.app.AmiroApp
import tv.amiro.app.browser.FilterProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/** Refreshes the ad-blocking lists (weekly, or when asked from Settings). */
class FilterUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val dir = FilterProvider.updatedDir(applicationContext).apply { mkdirs() }
        var updated = 0
        for (src in FilterSources.ALL) {
            val tmp = File(dir, src.fileName + ".tmp")
            val ok = runCatching { download(src.url, tmp) }.isSuccess && acceptDownloadedList(tmp, File(dir, src.fileName))
            if (ok) updated++
        }
        val app = applicationContext as? AmiroApp
        if (updated > 0) {
            FilterProvider.reload(applicationContext)
            app?.repository?.update { it.copy(settings = it.settings.copy(filtersUpdatedAt = System.currentTimeMillis())) }
        }
        app?.setStatus(if (updated > 0) "Ad-blocking lists updated." else "Could not update the lists. The current ones stay active.")
        if (updated == 0 && runAttemptCount < 3) Result.retry() else Result.success()
    }

    private fun download(url: String, to: File) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        c.setRequestProperty("User-Agent", "AmiroTV")
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            c.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private const val PERIODIC = "filters-weekly"
        private const val NOW = "filters-now"
        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<FilterUpdateWorker>(7, TimeUnit.DAYS)
                .setConstraints(network)
                .setInitialDelay(1, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runNow(context: Context) {
            val req = OneTimeWorkRequestBuilder<FilterUpdateWorker>().setConstraints(network).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, req)
        }
    }
}
