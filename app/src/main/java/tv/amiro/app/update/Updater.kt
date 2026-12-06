package tv.amiro.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tv.amiro.app.BuildConfig
import tv.amiro.core.update.ReleaseInfo
import tv.amiro.core.update.isNewer
import tv.amiro.core.update.parseLatestRelease
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Checks GitHub releases for a newer APK and hands it to the system installer. */
class Updater(private val context: Context) {
    suspend fun check(): ReleaseInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("https://api.github.com/repos/${BuildConfig.RELEASES_REPO}/releases/latest").openConnection() as HttpURLConnection
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.connectTimeout = 15_000
            c.readTimeout = 15_000
            try {
                if (c.responseCode != 200) return@runCatching null
                val info = parseLatestRelease(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
                info?.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }

    /** True when the user still has to allow installs from this app; opens that settings page. */
    fun needsInstallPermission(): Boolean {
        if (context.packageManager.canRequestPackageInstalls()) return false
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
        return true
    }

    suspend fun downloadAndInstall(info: ReleaseInfo, onProgress: (Float) -> Unit) {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val out = File(dir, "amiro-tv-${info.version}.apk")
            val c = URL(info.apkUrl).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = true
            c.connectTimeout = 20_000
            c.readTimeout = 60_000
            try {
                if (c.responseCode != 200) error("Download failed (HTTP ${c.responseCode})")
                val total = c.contentLengthLong.takeIf { it > 0 } ?: -1L
                c.inputStream.use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            if (total > 0) onProgress(done.toFloat() / total)
                        }
                    }
                }
            } finally {
                c.disconnect()
            }
            out
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    companion object {
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    }
}
