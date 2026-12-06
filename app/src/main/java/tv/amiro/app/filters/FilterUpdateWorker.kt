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
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/** Refreshes the ad-block lists weekly (and on demand from Settings). Bad downloads never replace good lists. */
class FilterUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val installer = FilterFileInstaller(File(applicationContext.filesDir, "filters"))
        var updated = 0
        for ((name, url) in SOURCES) {
            val text = runCatching { download(url) }.getOrNull() ?: continue
            if (installer.install(name, text)) updated++
        }
        if (updated > 0) {
            FilterProvider.reload(applicationContext)
            (applicationContext as? AmiroApp)?.repository?.update {
                it.copy(settings = it.settings.copy(filtersUpdatedAt = System.currentTimeMillis()))
            }
        }
        if (updated == 0) Result.retry() else Result.success()
    }

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        return try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        val SOURCES = mapOf(
            "easylist.txt" to "https://easylist.to/easylist/easylist.txt",
            "easyprivacy.txt" to "https://easylist.to/easylist/easyprivacy.txt",
            "ublock-filters.txt" to "https://ublockorigin.github.io/uAssets/filters/filters.txt",
            "fanboy-annoyance.txt" to "https://secure.fanboy.co.nz/fanboy-annoyance.txt",
        )
        private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<FilterUpdateWorker>(7, TimeUnit.DAYS).setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("filters-weekly", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runNow(context: Context) {
            val req = OneTimeWorkRequestBuilder<FilterUpdateWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork("filters-now", ExistingWorkPolicy.REPLACE, req)
        }
    }
}
