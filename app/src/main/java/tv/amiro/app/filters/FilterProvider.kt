package tv.amiro.app.filters

import android.content.Context
import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tv.amiro.core.filter.FilterEngine
import tv.amiro.core.filter.FilterSet
import tv.amiro.core.filter.FilterSnapshot
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Loads the ad-blocking filter lists off the main thread at background priority. Until they are ready [filters] is
 * null and the browser runs with popup and redirect protection only. Downloaded lists in filesDir/filters win over
 * bundled assets. Each built engine is saved as a [FilterSnapshot] in cacheDir, so later launches skip parsing the
 * text; a snapshot is rebuilt whenever its lists or the installed app change. The Standard engine is published
 * first and the Strict extra list follows.
 */
object FilterProvider {
    const val POPUPS = "amiro-popups.txt"
    val STANDARD = listOf("easylist.txt", "easyprivacy.txt", "ublock-filters.txt")
    val STRICT = listOf("fanboy-annoyance.txt")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _filters = MutableStateFlow<FilterSet?>(null)
    val filters: StateFlow<FilterSet?> = _filters.asStateFlow()

    @Volatile private var overridden = false
    @Volatile private var started = false
    private const val BUFFER = 64 * 1024

    fun init(context: Context) {
        if (started || overridden) return
        started = true
        val app = context.applicationContext
        scope.launch {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            try { reload(app) } finally { Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT) }
        }
    }

    /** Re-reads all lists (after a refresh), publishing Standard before Strict. */
    @Synchronized
    fun reload(context: Context) {
        val standard = engine(context, "standard", STANDARD + POPUPS)
        val relaxed = engine(context, "relaxed", listOf(POPUPS))
        val current = _filters.value
        if (!overridden) _filters.value = FilterSet(standard, current?.strictExtra ?: FilterEngine.EMPTY, relaxed)
        val strict = engine(context, "strict", STRICT)
        if (!overridden) _filters.value = FilterSet(standard, strict, relaxed)
    }

    fun overrideForTest(set: FilterSet) {
        overridden = true
        _filters.value = set
    }

    private fun engine(context: Context, key: String, names: List<String>): FilterEngine {
        val fingerprint = fingerprint(context, names)
        val snapshot = File(File(context.cacheDir, "filters"), "$key.bin")
        if (snapshot.isFile) {
            val cached = runCatching {
                BufferedInputStream(FileInputStream(snapshot), BUFFER).use { FilterSnapshot.read(it, fingerprint) }
            }.getOrNull()
            if (cached != null) return cached
        }
        val texts = names.mapNotNull { readList(context, it) }
        val built = FilterEngine.build(texts.map { it.lineSequence() })
        runCatching {
            snapshot.parentFile?.mkdirs()
            val tmp = File(snapshot.parentFile, "$key.tmp")
            BufferedOutputStream(FileOutputStream(tmp), BUFFER).use { FilterSnapshot.write(built, fingerprint, it) }
            if (!tmp.renameTo(snapshot)) tmp.delete()
        }
        return built
    }

    /** Changes whenever a list is downloaded again, the app is reinstalled or updated, or the snapshot format changes. */
    private fun fingerprint(context: Context, names: List<String>): String {
        val installed = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        }.getOrDefault(0L)
        return buildString {
            append("v").append(FilterSnapshot.VERSION).append(";app=").append(installed)
            for (name in names) {
                val f = downloadedFile(context, name)
                append(';').append(name).append('=')
                if (f.isFile) append(f.length()).append('@').append(f.lastModified()) else append("asset")
            }
        }
    }

    fun downloadedFile(context: Context, name: String) = File(File(context.filesDir, "filters"), name)

    private fun readList(context: Context, name: String): String? {
        val downloaded = downloadedFile(context, name)
        if (downloaded.isFile) return runCatching { downloaded.readText() }.getOrNull()
        return runCatching { context.assets.open("filters/$name").bufferedReader().use { it.readText() } }.getOrNull()
    }
}
