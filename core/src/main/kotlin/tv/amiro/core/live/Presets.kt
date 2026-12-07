package tv.amiro.core.live

import tv.amiro.core.model.AppState
import tv.amiro.core.model.LiveSettings

/**
 * A built-in channel list. Only the playlists recommended by the "M3U and Xtream Streaming Guide" research are offered,
 * and there is no way to add a third-party playlist from inside the app (see the IPTV plan, risk controls).
 */
data class PlaylistPreset(
    val id: String,
    val name: String,
    val url: String,
    val enabledByDefault: Boolean,
    /** Groups shown when the list is first turned on; null shows every group. Free-TV groups are countries. */
    val defaultGroups: Set<String>? = null,
    val note: String? = null,
)

object LivePresets {
    val all: List<PlaylistPreset> = listOf(
        PlaylistPreset(
            id = "freetv",
            name = "Free-TV",
            url = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8",
            enabledByDefault = true,
            defaultGroups = setOf("Egypt"),
            note = "Curated free-to-air channels, grouped by country",
        ),
        PlaylistPreset(
            id = "iptv-eg",
            name = "Egypt",
            url = "https://iptv-org.github.io/iptv/countries/eg.m3u",
            enabledByDefault = true,
            note = "iptv-org, Egyptian channels",
        ),
        PlaylistPreset(
            id = "iptv-news",
            name = "News",
            url = "https://iptv-org.github.io/iptv/categories/news.m3u",
            enabledByDefault = false,
            note = "iptv-org, news channels worldwide",
        ),
        PlaylistPreset(
            id = "iptv-sports",
            name = "Sports",
            url = "https://iptv-org.github.io/iptv/categories/sports.m3u",
            enabledByDefault = false,
            note = "iptv-org, sports channels worldwide",
        ),
        PlaylistPreset(
            id = "iptv-all",
            name = "All channels",
            url = "https://iptv-org.github.io/iptv/index.m3u",
            enabledByDefault = false,
            note = "iptv-org full index, about 10,000 channels, slower to load",
        ),
    )

    fun byId(id: String): PlaylistPreset? = all.firstOrNull { it.id == id }

    val defaultEnabled: List<String> get() = all.filter { it.enabledByDefault }.map { it.id }
}

/** The presets turned on, in preset order. */
fun LiveSettings.enabledPresets(): List<PlaylistPreset> = LivePresets.all.filter { it.id in enabledPlaylists }

/** The groups shown for [preset]: the user's choice if any, else the preset default (null means all groups). */
fun LiveSettings.groupsFor(preset: PlaylistPreset): Set<String>? = groups[preset.id] ?: preset.defaultGroups

/** The channels of [preset] the user sees and zaps through, after hidden groups are removed. */
fun LiveSettings.visibleChannels(preset: PlaylistPreset, channels: List<Channel>): List<Channel> {
    val g = groupsFor(preset) ?: return channels
    return channels.filter { it.group in g }
}

fun AppState.togglePlaylist(id: String): AppState {
    val on = id in live.enabledPlaylists
    val next = if (on) live.enabledPlaylists - id else LivePresets.all.map { it.id }.filter { it in live.enabledPlaylists || it == id }
    return copy(live = live.copy(enabledPlaylists = next))
}

fun AppState.toggleGroup(preset: PlaylistPreset, group: String): AppState {
    val current = live.groupsFor(preset)
    val next = when {
        current == null -> setOf(group) // From "all groups" to just this one.
        group in current -> current - group
        else -> current + group
    }
    return copy(live = live.copy(groups = live.groups + (preset.id to next)))
}

/** Remembers the last channel watched, so Home can offer it first. */
fun AppState.recordChannel(playlistId: String, url: String): AppState =
    copy(live = live.copy(lastPlaylist = playlistId, lastChannelUrl = url))
