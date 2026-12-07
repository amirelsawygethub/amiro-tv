package tv.amiro.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class BlockLevel { STANDARD, STRICT, RELAXED }

@Serializable
enum class NavMode { LINKS, POINTER }

@Serializable
data class Site(
    val id: String,
    val name: String,
    val url: String,
    val logoUrl: String? = null,
    val blockLevel: BlockLevel = BlockLevel.STANDARD,
    val mobileLayout: Boolean = false,
    val navMode: NavMode = NavMode.LINKS,
    val trustedHosts: Set<String> = emptySet(),
)

@Serializable
data class WatchEntry(
    val url: String,
    val siteId: String,
    val title: String,
    val imageUrl: String?,
    val lastWatchedAt: Long,
)

@Serializable
data class Settings(
    val defaultBlockLevel: BlockLevel = BlockLevel.STANDARD,
    val pinHash: String? = null,
    val lastUpdateCheckAt: Long = 0,
    val filtersUpdatedAt: Long = 0,
)

@Serializable
data class LiveSettings(
    /** Preset ids from tv.amiro.core.live.LivePresets, in preset order. */
    val enabledPlaylists: List<String> = listOf("freetv", "iptv-eg"),
    /** Groups shown per preset id; a missing entry means the preset's default. */
    val groups: Map<String, Set<String>> = emptyMap(),
    val lastPlaylist: String? = null,
    val lastChannelUrl: String? = null,
)

@Serializable
data class AppState(
    val sites: List<Site>,
    val continueWatching: List<WatchEntry> = emptyList(),
    val myList: List<WatchEntry> = emptyList(),
    val settings: Settings = Settings(),
    val live: LiveSettings = LiveSettings(),
) {
    companion object {
        fun defaults(): AppState = AppState(
            sites = listOf(
                Site(id = "cno", name = "cno.to", url = "https://cno.to/"),
                Site(id = "okru", name = "ok.ru", url = "https://ok.ru/video"),
            ),
        )
    }
}
