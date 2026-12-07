package tv.amiro.core.live

/** One playable live channel from an M3U playlist. */
data class Channel(
    val name: String,
    val url: String,
    val logoUrl: String? = null,
    val group: String? = null,
    val tvgId: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null,
    /** The playlist marks the channel as geo-blocked, so it may not play outside its country. */
    val geoBlocked: Boolean = false,
)

data class Playlist(
    val channels: List<Channel>,
    /** Guide (XMLTV) addresses from the x-tvg-url or url-tvg header; used from Phase 2. */
    val epgUrls: List<String> = emptyList(),
    /** Entries left out because the link cannot play in the native player (YouTube, Twitch, http when not allowed). */
    val skipped: Int = 0,
)

/**
 * Streaming M3U / M3U8 (extended M3U) parser. It reads line by line, so a 10,000-channel list never sits in memory as one string.
 * It understands #EXTINF attributes (tvg-id, tvg-logo, group-title), #EXTGRP, #EXTVLCOPT user agent and referrer,
 * and the Free-TV name markers (Ⓖ geo-blocked, Ⓨ YouTube, Ⓣ Twitch, Ⓢ not 24/7).
 */
object M3uParser {
    private val attr = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
    private val notPlayableHosts = listOf("youtube.com", "youtu.be", "twitch.tv", "dailymotion.com", "facebook.com")
    private val bracketTags = Regex("""\s*\[(?:Not 24/7|Geo-blocked)]""", RegexOption.IGNORE_CASE)
    private val resolution = Regex("""\s*\((?:\d{3,4}[pi]|4K|SD|HD)\)""", RegexOption.IGNORE_CASE)

    fun parse(lines: Sequence<String>, allowHttp: Boolean = true, maxChannels: Int = 20_000): Playlist {
        val channels = ArrayList<Channel>()
        val epg = ArrayList<String>()
        var skipped = 0
        var pending: Channel? = null
        var pendingUnplayable = false
        var first = true
        for (raw in lines) {
            val line = (if (first) raw.removePrefix("﻿") else raw).trim()
            first = false
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTM3U") -> {
                    val attrs = attributes(line)
                    (attrs["x-tvg-url"] ?: attrs["url-tvg"])?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.let { epg += it }
                }
                line.startsWith("#EXTINF") -> {
                    pending = extinf(line)
                    pendingUnplayable = line.substringAfterLast(',').let { 'Ⓨ' in it || 'Ⓣ' in it }
                }
                line.startsWith("#EXTGRP:") -> pending = pending?.let { if (it.group == null) it.copy(group = line.substringAfter(':').trim().ifEmpty { null }) else it }
                line.startsWith("#EXTVLCOPT:") -> {
                    val opt = line.substringAfter(':')
                    val value = opt.substringAfter('=', "").trim().ifEmpty { null }
                    pending = when (opt.substringBefore('=').trim().lowercase()) {
                        "http-user-agent" -> pending?.copy(userAgent = value)
                        "http-referrer", "http-referer" -> pending?.copy(referrer = value)
                        else -> pending
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val entry = pending ?: Channel(name = line, url = line)
                    val unplayable = pending != null && pendingUnplayable
                    pending = null
                    pendingUnplayable = false
                    val ch = entry.copy(url = line)
                    if (!unplayable && playable(ch, allowHttp)) {
                        if (channels.size < maxChannels) channels += ch
                    } else skipped++
                }
            }
        }
        return Playlist(channels, epg, skipped)
    }

    fun parse(text: String, allowHttp: Boolean = true): Playlist = parse(text.lineSequence(), allowHttp)

    private fun attributes(line: String): Map<String, String> =
        attr.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }

    private fun extinf(line: String): Channel {
        val attrs = attributes(line)
        // The display name follows the first comma that is outside a quoted attribute value.
        var inQuotes = false
        var comma = -1
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') inQuotes = !inQuotes
            else if (c == ',' && !inQuotes) { comma = i; break }
        }
        val rawName = if (comma >= 0) line.substring(comma + 1).trim() else ""
        val markers = rawName.filter { it in "ⒼⓎⓉⓈ" }
        val name = cleanName(rawName).ifEmpty { attrs["tvg-name"]?.trim().orEmpty() }.ifEmpty { "Channel" }
        return Channel(
            name = name,
            url = "",
            logoUrl = attrs["tvg-logo"]?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
            group = attrs["group-title"]?.trim()?.ifEmpty { null },
            tvgId = attrs["tvg-id"]?.trim()?.ifEmpty { null },
            geoBlocked = 'Ⓖ' in markers || rawName.contains("[Geo-blocked]", ignoreCase = true),
        )
    }

    internal fun cleanName(raw: String): String =
        raw.filterNot { it in "ⒼⓎⓉⓈ" }.replace(bracketTags, "").replace(resolution, "").replace(Regex("\\s+"), " ").trim()

    private fun playable(ch: Channel, allowHttp: Boolean): Boolean {
        val url = ch.url
        val scheme = url.substringBefore("://", "").lowercase()
        if (scheme != "https" && !(allowHttp && scheme == "http")) return false
        val host = url.substringAfter("://").substringBefore('/').substringBefore(':').lowercase()
        return notPlayableHosts.none { host == it || host.endsWith(".$it") }
    }
}

/** The channel [delta] steps from [index], wrapping at both ends (channel up past the last channel returns to the first). */
fun zap(index: Int, size: Int, delta: Int): Int {
    if (size <= 0) return 0
    return Math.floorMod(index + delta, size)
}
