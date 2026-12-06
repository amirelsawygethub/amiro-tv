package tv.amiro.core.library

import tv.amiro.core.model.AppState
import tv.amiro.core.model.Site
import tv.amiro.core.model.WatchEntry

private const val CONTINUE_CAP = 30
private const val MY_LIST_CAP = 100

private fun key(url: String) = url.substringBefore('#')

fun AppState.recordWatch(entry: WatchEntry): AppState {
    val k = key(entry.url)
    return copy(continueWatching = (listOf(entry) + continueWatching.filter { key(it.url) != k }).take(CONTINUE_CAP))
}

fun AppState.isInMyList(url: String): Boolean = myList.any { key(it.url) == key(url) }

fun AppState.toggleMyList(entry: WatchEntry): AppState {
    val k = key(entry.url)
    return if (isInMyList(entry.url)) copy(myList = myList.filter { key(it.url) != k })
    else copy(myList = (listOf(entry) + myList).take(MY_LIST_CAP))
}

fun AppState.removeSite(siteId: String): AppState = copy(
    sites = sites.filter { it.id != siteId },
    continueWatching = continueWatching.filter { it.siteId != siteId },
    myList = myList.filter { it.siteId != siteId },
)

fun AppState.moveSite(siteId: String, delta: Int): AppState {
    val from = sites.indexOfFirst { it.id == siteId }
    if (from < 0) return this
    val to = (from + delta).coerceIn(0, sites.lastIndex)
    if (to == from) return this
    val list = sites.toMutableList()
    list.add(to, list.removeAt(from))
    return copy(sites = list)
}

fun AppState.upsertSite(site: Site): AppState {
    val i = sites.indexOfFirst { it.id == site.id }
    return if (i < 0) copy(sites = sites + site) else copy(sites = sites.toMutableList().also { it[i] = site })
}

fun AppState.featured(): WatchEntry? =
    continueWatching.maxByOrNull { it.lastWatchedAt } ?: myList.firstOrNull()

fun AppState.clearHistory(): AppState = copy(continueWatching = emptyList())
