package tv.amiro.app.filters

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tv.amiro.core.filter.FilterEngine
import tv.amiro.core.filter.FilterSet
import java.io.File

/**
 * Loads the ad-blocking filter lists off the main thread. Until they are ready [filters] is null and the browser
 * runs with popup and redirect protection only. Downloaded lists in filesDir/filters win over bundled assets.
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

    fun init(context: Context) {
        if (started || overridden) return
        started = true
        val app = context.applicationContext
        scope.launch { reload(app) }
    }

    /** Re-reads all lists (after a refresh). */
    fun reload(context: Context) {
        val set = load(context)
        if (!overridden) _filters.value = set
    }

    fun overrideForTest(set: FilterSet) {
        overridden = true
        _filters.value = set
    }

    private fun load(context: Context): FilterSet {
        fun engine(names: List<String>): FilterEngine {
            val texts = names.mapNotNull { readList(context, it) }
            return FilterEngine.build(texts.map { it.lineSequence() })
        }
        return FilterSet(
            standard = engine(STANDARD + POPUPS),
            strictExtra = engine(STRICT),
            relaxed = engine(listOf(POPUPS)),
        )
    }

    fun downloadedFile(context: Context, name: String) = File(File(context.filesDir, "filters"), name)

    private fun readList(context: Context, name: String): String? {
        val downloaded = downloadedFile(context, name)
        if (downloaded.isFile) return runCatching { downloaded.readText() }.getOrNull()
        return runCatching { context.assets.open("filters/$name").bufferedReader().use { it.readText() } }.getOrNull()
    }
}
