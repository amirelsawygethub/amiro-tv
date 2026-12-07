package tv.amiro.app.ui.live

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import tv.amiro.app.live.rememberLiveLoads
import tv.amiro.app.ui.Navigator
import tv.amiro.app.ui.Screen
import tv.amiro.core.live.Channel
import tv.amiro.core.live.LivePresets
import tv.amiro.core.live.recordChannel
import tv.amiro.core.live.visibleChannels
import tv.amiro.core.live.zap
import tv.amiro.core.model.AppState

private const val BANNER_MS = 4_000L
private const val ZAP_SETTLE_MS = 350L
private const val DEFAULT_USER_AGENT = "AmiroTV/1.0 (Linux; Android) ExoPlayer"

/**
 * Full-screen live channel player. Up or Channel+ goes to the next channel, Down or Channel- to the previous one,
 * OK shows the channel banner, Back returns to where the channel was opened.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    screen: Screen.LivePlayer,
    state: AppState,
    nav: Navigator,
    onUpdate: ((AppState) -> AppState) -> Unit,
) {
    BackHandler { nav.back() }
    val context = LocalContext.current
    val loads by rememberLiveLoads()
    val preset = LivePresets.byId(screen.playlistId)
    val channels: List<Channel> = remember(loads, state.live, preset) {
        if (preset == null) emptyList() else state.live.visibleChannels(preset, loads[preset.id]?.channels.orEmpty())
    }

    var currentUrl by remember { mutableStateOf(screen.url) }
    val index = channels.indexOfFirst { it.url == currentUrl }
    val channel = channels.getOrNull(index)

    var bannerTick by remember { mutableIntStateOf(0) }
    var showBanner by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var firstPlay by remember { mutableStateOf(true) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    buffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY) error = null
                }

                override fun onPlayerError(e: PlaybackException) {
                    if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                        // The stream moved on while we were buffering: jump back to the live edge.
                        seekToDefaultPosition()
                        prepare()
                        return
                    }
                    buffering = false
                    error = describe(e)
                    showBanner = true
                }
            })
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    // Stop the stream when the TV leaves the app (Home button, screen off) and resume on return.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> player.stop()
                Lifecycle.Event.ON_START -> if (player.mediaItemCount > 0) { player.prepare(); player.play() }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(channel?.url) {
        val ch = channel ?: return@LaunchedEffect
        showBanner = true
        bannerTick++
        // While zapping quickly, only the channel you stop on starts loading.
        if (!firstPlay) delay(ZAP_SETTLE_MS)
        firstPlay = false
        error = null
        buffering = true
        player.setMediaSource(mediaSourceFor(ch))
        player.prepare()
        player.play()
        onUpdate { it.recordChannel(screen.playlistId, ch.url) }
    }
    LaunchedEffect(bannerTick, error) {
        if (error == null) { delay(BANNER_MS); showBanner = false }
    }

    fun step(delta: Int) {
        if (channels.isEmpty()) return
        currentUrl = channels[zap(index.coerceAtLeast(0), channels.size, delta)].url
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                val delta = when (e.key) {
                    Key.DirectionUp, Key.ChannelUp, Key.PageUp -> 1
                    Key.DirectionDown, Key.ChannelDown, Key.PageDown -> -1
                    else -> 0
                }
                when {
                    delta != 0 -> { if (e.type == KeyEventType.KeyDown) step(delta); true }
                    e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter -> {
                        if (e.type == KeyEventType.KeyUp) { showBanner = !showBanner; bannerTick++ }
                        true
                    }
                    else -> false
                }
            }
            .testTag("live:player"),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setKeepContentOnPlayerReset(false)
                    keepScreenOn = true
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (channel == null) {
            Message("This channel is no longer in the list.", "Press Back to choose another one.", Modifier.align(Alignment.Center))
        } else {
            val err = error
            if (err != null) {
                Message("${channel.name} is not playing right now.", "$err\nPress Up or Down for another channel.", Modifier.align(Alignment.Center))
            } else if (buffering) {
                Text("Loading…", color = Color.White, fontSize = 22.sp, modifier = Modifier.align(Alignment.Center).testTag("live:buffering"))
            }
            if (showBanner || err != null) {
                Banner(channel, index + 1, channels.size, preset?.name.orEmpty(), Modifier.align(Alignment.BottomStart))
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun mediaSourceFor(ch: Channel) = run {
    val http = DefaultHttpDataSource.Factory()
        .setUserAgent(ch.userAgent ?: DEFAULT_USER_AGENT)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(10_000)
        .setReadTimeoutMs(15_000)
    if (ch.referrer != null) http.setDefaultRequestProperties(mapOf("Referer" to ch.referrer!!))
    val item = MediaItem.Builder()
        .setUri(ch.url)
        .apply { if (ch.url.contains(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
        .setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setMaxPlaybackSpeed(1.02f).build())
        .build()
    DefaultMediaSourceFactory(http).createMediaSource(item)
}

private fun describe(e: PlaybackException): String = when (e.errorCode) {
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "The channel's server refused the stream. It may be offline or limited to its own country."
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "The channel's server did not answer."
    PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> "This channel uses an insecure http link, which is turned off."
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "This TV cannot decode the channel's video or audio format."
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> "The channel's stream is not in a format the player understands."
    else -> "Playback error (${e.errorCodeName})."
}

@Composable
private fun Message(title: String, detail: String, modifier: Modifier) {
    Column(
        modifier
            .padding(48.dp)
            .background(Color(0xCC000000), RoundedCornerShape(12.dp))
            .padding(32.dp)
            .testTag("live:error"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(detail, color = Color(0xFFB8C2CC), fontSize = 18.sp)
    }
}

@Composable
private fun Banner(channel: Channel, number: Int, total: Int, listName: String, modifier: Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
            .padding(horizontal = 48.dp, vertical = 32.dp)
            .testTag("live:banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (channel.logoUrl != null) {
            AsyncImage(model = channel.logoUrl, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(96.dp, 64.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(channel.name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            val extra = listOfNotNull(listName.ifEmpty { null }, channel.group, if (channel.geoBlocked) "may be limited to its country" else null)
            Text("$number of $total  ·  ${extra.joinToString("  ·  ")}", color = Color(0xFFB8C2CC), fontSize = 18.sp, maxLines = 1)
            Text("Up / Down: change channel   OK: hide this   Back: leave", color = Color(0xFF7C8A96), fontSize = 14.sp)
        }
    }
}
