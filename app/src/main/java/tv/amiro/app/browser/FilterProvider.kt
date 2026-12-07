package tv.amiro.app.browser

import android.content.Context
import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.io.InputStream

/**
 * Loads ad-blocking lists (updated copies in filesDir win over the copies built into the app) off the main thread
 * at background priority. Each built engine is saved as a [FilterSnapshot] in cacheDir, so later launches skip
 * parsing the text; a snapshot is rebuilt when its lists change or the app is reinstalled or updated. Standard
 * and the popup list are published first; the Strict extra list follows.
 */
object FilterProvider {
    val STANDARD_LISTS = listOf("easylist.txt", "easyprivacy.txt", "ublock-filters.txt")
    val STRICT_LISTS = listOf("fanboy-annoyance.txt")
    const val POPUP_LIST = "amiro-popups.txt"

    private val _filters = MutableStateFlow<FilterSet?>(null)
    /** Null until the first load completes; the browser still blocks popups and redirects meanwhile. */
    val filters: StateFlow<FilterSet?> = _filters.asStateFlow()

    fun current(): FilterSet = _filters.value ?: FilterSet.EMPTY

    @androidx.annotation.VisibleForTesting
    fun setForTests(set: FilterSet) { _filters.value = set }

    fun updatedDir(context: Context) = File(context.filesDir, "filters")

    fun init(context: Context, scope: CoroutineScope) {
        val app = context.applicationContext
        scope.launch(Dispatchers.Default) {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            try { reload(app) } finally { Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT) }
        }
    }

    @Synchronized
    fun reload(context: Context) {
        val standard = engine(context, "standard", STANDARD_LISTS)
        val relaxed = engine(context, "relaxed", listOf(POPUP_LIST))
        _filters.value = FilterSet(standard = standard, strictExtra = _filters.value?.strictExtra ?: FilterEngine.EMPTY, relaxed = relaxed)
        val strict = engine(context, "strict", STRICT_LISTS)
        _filters.value = FilterSet(standard = standard, strictExtra = strict, relaxed = relaxed)
    }

    private fun engine(context: Context, key: String, names: List<String>): FilterEngine {
        val fingerprint = fingerprint(context, names)
        val snapshot = File(File(context.cacheDir, "filters"), "$key.bin")
        if (snapshot.isFile) {
            runCatching {
                BufferedInputStream(FileInputStream(snapshot), BUFFER).use { FilterSnapshot.read(it, fingerprint) }
            }.getOrNull()?.let { return it }
        }
        val streams = names.mapNotNull { open(context, it) }
        val built = try {
            FilterEngine.build(streams.map { it.bufferedReader().lineSequence() })
        } finally {
            streams.forEach { runCatching { it.close() } }
        }
        runCatching {
            snapshot.parentFile?.mkdirs()
            val tmp = File(snapshot.parentFile, "$key.tmp")
            BufferedOutputStream(FileOutputStream(tmp), BUFFER).use { FilterSnapshot.write(built, fingerprint, it) }
            if (!tmp.renameTo(snapshot)) tmp.delete()
        }
        return built
    }

    private fun open(context: Context, name: String): InputStream? {
        val f = File(updatedDir(context), name)
        if (f.isFile && f.length() > 0) return f.inputStream()
        return runCatching { context.assets.open("filters/$name") }.getOrNull()
    }

    /** Changes when a list is downloaded again, the app is reinstalled or updated, or the snapshot format changes. */
    private fun fingerprint(context: Context, names: List<String>): String {
        val installed = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        return buildString {
            append("v").append(FilterSnapshot.VERSION).append(";app=").append(installed)
            for (name in names) {
                val f = File(updatedDir(context), name)
                append(';').append(name).append('=')
                if (f.isFile && f.length() > 0) append(f.length()).append('@').append(f.lastModified()) else append("asset")
            }
        }
    }

    private const val BUFFER = 64 * 1024
}
