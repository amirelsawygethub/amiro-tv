package tv.amiro.core.filter

import tv.amiro.core.model.BlockLevel
import tv.amiro.core.model.Site

/**
 * The loaded filter engines. [standard] is EasyList, EasyPrivacy and uBlock filters plus the Amiro popup list;
 * [strictExtra] adds annoyance lists; [relaxed] is the Amiro popup list alone.
 */
class FilterSet(
    val standard: FilterEngine,
    val strictExtra: FilterEngine,
    val relaxed: FilterEngine = FilterEngine.EMPTY,
)

fun shouldBlockRequest(filters: FilterSet, site: Site, url: String, pageUrl: String, type: ResourceType): Boolean =
    when (site.blockLevel) {
        BlockLevel.RELAXED -> filters.relaxed.shouldBlock(url, pageUrl, type)
        BlockLevel.STANDARD -> filters.standard.shouldBlock(url, pageUrl, type)
        BlockLevel.STRICT -> filters.standard.shouldBlock(url, pageUrl, type) ||
            filters.strictExtra.shouldBlock(url, pageUrl, type)
    }
