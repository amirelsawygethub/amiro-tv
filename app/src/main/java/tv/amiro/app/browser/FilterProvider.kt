package tv.amiro.app.browser

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tv.amiro.core.filter.FilterEngine
import tv.amiro.core.filter.FilterSet
import java.io.File
import java.io.InputStream

/** Loads ad-blocking lists (updated copies in filesDir win over the copies built into the app) off the main thread. */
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
        scope.launch(Dispatchers.Default) { reload(app) }
    }

    fun reload(context: Context) {
        fun open(name: String): InputStream? {
            val f = File(updatedDir(context), name)
            if (f.isFile && f.length() > 0) return f.inputStream()
            return runCatching { context.assets.open("filters/$name") }.getOrNull()
        }
        fun engine(names: List<String>): FilterEngine {
            val streams = names.mapNotNull(::open)
            return try {
                FilterEngine.build(streams.map { it.bufferedReader().lineSequence() })
            } finally {
                streams.forEach { runCatching { it.close() } }
            }
        }
        _filters.value = FilterSet(standard = engine(STANDARD_LISTS), strictExtra = engine(STRICT_LISTS), relaxed = engine(listOf(POPUP_LIST)))
    }
}
