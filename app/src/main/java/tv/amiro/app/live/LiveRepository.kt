package tv.amiro.app.live

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tv.amiro.core.live.Channel
import tv.amiro.core.live.LivePresets
import tv.amiro.core.live.M3uParser
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Plain http streams are allowed. Many broadcasters only publish http links; this matches
 * android:usesCleartextTraffic in the manifest. Set both to false for an https-only app.
 */
const val ALLOW_HTTP_STREAMS = true

/** Channel list state for one playlist preset. */
data class PlaylistLoad(
    val channels: List<Channel> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val updatedAt: Long = 0,
)

/**
 * Downloads the enabled playlists, keeps a copy on the TV so Live TV opens instantly, and refreshes the copy
 * when it is older than [maxAgeMs]. Nothing is sent anywhere: the only requests are the playlist downloads.
 */
class LiveRepository(
    private val dir: File,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxAgeMs: Long = 6 * 60 * 60 * 1000L,
    private val download: (String, File) -> Unit = ::httpDownload,
) {
    private val _state = MutableStateFlow<Map<String, PlaylistLoad>>(emptyMap())
    val state: StateFlow<Map<String, PlaylistLoad>> = _state.asStateFlow()
    private val jobs = mutableMapOf<String, Job>()

    /** Loads each preset in [ids] that is not loaded yet or is out of date. Safe to call often. */
    fun ensure(ids: List<String>) = ids.forEach { start(it, force = false) }

    /** Downloads [ids] again now. */
    fun refresh(ids: List<String>) = ids.forEach { start(it, force = true) }

    private fun cacheFile(id: String) = File(dir, "$id.m3u")

    private fun start(id: String, force: Boolean) {
        val preset = LivePresets.byId(id) ?: return
        synchronized(jobs) {
            if (jobs[id]?.isActive == true) return
            val current = _state.value[id]
            if (!force && current != null && current.error == null && clock() - current.updatedAt < maxAgeMs) return
            jobs[id] = scope.launch(io) { load(id, preset.url, force) }
        }
    }

    private fun set(id: String, change: (PlaylistLoad) -> PlaylistLoad) =
        _state.update { it + (id to change(it[id] ?: PlaylistLoad())) }

    private fun parse(file: File) = file.bufferedReader().useLines { M3uParser.parse(it, allowHttp = ALLOW_HTTP_STREAMS) }

    private fun load(id: String, url: String, force: Boolean) {
        set(id) { it.copy(loading = true, error = null) }
        val cache = cacheFile(id)
        // Show the saved copy first so the row fills straight away.
        if (cache.exists() && _state.value[id]?.channels.isNullOrEmpty()) {
            runCatching { parse(cache) }.getOrNull()?.takeIf { it.channels.isNotEmpty() }?.let { p ->
                set(id) { it.copy(channels = p.channels, updatedAt = cache.lastModified()) }
            }
        }
        if (!force && cache.exists() && clock() - cache.lastModified() < maxAgeMs) {
            set(id) { it.copy(loading = false) }
            return
        }
        try {
            dir.mkdirs()
            val tmp = File(dir, "$id.m3u.tmp")
            download(url, tmp)
            val playlist = parse(tmp)
            if (playlist.channels.isEmpty()) {
                tmp.delete()
                error("The list has no playable channels")
            }
            if (!tmp.renameTo(cache)) { tmp.copyTo(cache, overwrite = true); tmp.delete() }
            set(id) { PlaylistLoad(channels = playlist.channels, loading = false, error = null, updatedAt = clock()) }
        } catch (e: Exception) {
            set(id) { it.copy(loading = false, error = e.message ?: "Could not load the list") }
        }
    }
}

private fun httpDownload(url: String, to: File) {
    var target = URL(url)
    repeat(5) {
        val conn = (target.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "AmiroTV")
        }
        try {
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: error("Redirect without a location")
                target = URL(target, loc)
                return@repeat
            }
            if (code != 200) error("The list server answered $code")
            conn.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
            return
        } finally {
            conn.disconnect()
        }
    }
    error("Too many redirects")
}
