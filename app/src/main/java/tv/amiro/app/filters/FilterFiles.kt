package tv.amiro.app.filters

import java.io.File

data class FilterSource(val fileName: String, val url: String)

object FilterSources {
    val ALL = listOf(
        FilterSource("easylist.txt", "https://raw.githubusercontent.com/easylist/easylist/gh-pages/easylist.txt"),
        FilterSource("easyprivacy.txt", "https://raw.githubusercontent.com/easylist/easylist/gh-pages/easyprivacy.txt"),
        FilterSource("ublock-filters.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt"),
        FilterSource("fanboy-annoyance.txt", "https://raw.githubusercontent.com/easylist/easylist/gh-pages/fanboy-annoyance.txt"),
    )
}

const val MIN_RULE_LINES = 1000

/**
 * Moves a freshly downloaded list into place only if it looks like a real filter list,
 * so a failed or captive-portal download can never wipe out working ad blocking.
 */
fun acceptDownloadedList(download: File, target: File, minRuleLines: Int = MIN_RULE_LINES): Boolean {
    try {
        val ok = download.isFile && download.bufferedReader().use { r ->
            val first = r.readLine()?.trim()?.lowercase() ?: return@use false
            if (first.startsWith("<!doctype") || first.startsWith("<html")) return@use false
            var rules = if (first.isNotEmpty() && !first.startsWith("!") && !first.startsWith("[")) 1 else 0
            r.lineSequence().forEach { l -> if (l.isNotBlank() && !l.startsWith("!")) rules++ }
            rules >= minRuleLines
        }
        if (!ok) return false
        target.parentFile?.mkdirs()
        if (!download.renameTo(target)) {
            download.copyTo(target, overwrite = true)
        }
        return true
    } finally {
        if (download.exists()) download.delete()
    }
}
