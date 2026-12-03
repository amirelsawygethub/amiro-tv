package tv.amiro.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tv.amiro.core.update.ReleaseInfo
import tv.amiro.core.update.isNewer
import tv.amiro.core.update.parseLatestRelease
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Checks GitHub for a newer Amiro TV and hands the downloaded APK to Android's installer. */
class Updater(private val context: Context, private val releasesApi: String, private val currentVersion: String) {

    /** Newer release, or null when up to date. Throws on network failure. */
    suspend fun check(): ReleaseInfo? = withContext(Dispatchers.IO) {
        val c = URL(releasesApi).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "AmiroTV")
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val info = parseLatestRelease(c.inputStream.bufferedReader().use { it.readText() })
            info?.takeIf { isNewer(it.version, currentVersion) }
        } finally {
            c.disconnect()
        }
    }

    suspend fun download(info: ReleaseInfo): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "amiro-tv-${info.version}.apk")
        var url = info.apkUrl
        repeat(5) { // follow GitHub's redirect to its download host
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", "AmiroTV")
            try {
                when (c.responseCode) {
                    in 300..399 -> { url = c.getHeaderField("Location") ?: error("Redirect without location"); return@repeat }
                    200 -> { c.inputStream.use { i -> out.outputStream().use { i.copyTo(it) } }; return@withContext out }
                    else -> error("HTTP ${c.responseCode}")
                }
            } finally {
                c.disconnect()
            }
        }
        error("Too many redirects")
    }

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Opens the system screen where the user allows Amiro TV to install updates. Some TV builds lack the
     * per-app screen, so fall back to the general list, then to Security settings. False if none exists.
     */
    fun openInstallPermissionSettings(): Boolean = listOf(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
        Intent(Settings.ACTION_SECURITY_SETTINGS),
    ).any { tryStart(it) }

    /** False when the TV has no installer screen to hand the update to. */
    fun install(apk: File): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        return tryStart(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    private fun tryStart(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: android.content.ActivityNotFoundException) { false } catch (_: SecurityException) { false }
}
