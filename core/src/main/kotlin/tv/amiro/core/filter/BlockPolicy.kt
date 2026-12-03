package tv.amiro.core.filter

import tv.amiro.core.model.BlockLevel
import tv.amiro.core.model.Site

/** The three engines the browser uses: standard lists, strict-only extras, and the always-on popup/redirect list. */
class FilterSet(val standard: FilterEngine, val strictExtra: FilterEngine, val relaxed: FilterEngine) {
    companion object { val EMPTY = FilterSet(FilterEngine.EMPTY, FilterEngine.EMPTY, FilterEngine.EMPTY) }
}

fun shouldBlockRequest(filters: FilterSet, site: Site, url: String, pageUrl: String, type: ResourceType): Boolean {
    if (filters.relaxed.shouldBlock(url, pageUrl, type)) return true
    return when (site.blockLevel) {
        BlockLevel.RELAXED -> false
        BlockLevel.STANDARD -> filters.standard.shouldBlock(url, pageUrl, type)
        BlockLevel.STRICT -> filters.standard.shouldBlock(url, pageUrl, type) || filters.strictExtra.shouldBlock(url, pageUrl, type)
    }
}

fun cosmeticCssFor(filters: FilterSet, site: Site, pageHost: String): String = when (site.blockLevel) {
    BlockLevel.RELAXED -> ""
    BlockLevel.STANDARD -> filters.standard.cosmeticCss(pageHost)
    BlockLevel.STRICT -> listOf(filters.standard.cosmeticCss(pageHost), filters.strictExtra.cosmeticCss(pageHost))
        .filter { it.isNotEmpty() }.joinToString("\n")
}
