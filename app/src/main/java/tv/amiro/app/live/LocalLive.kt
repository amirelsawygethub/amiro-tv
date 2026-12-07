package tv.amiro.app.live

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow

/** Provided by MainActivity; null in UI tests, where Live TV rows are simply not shown. */
val LocalLive = staticCompositionLocalOf<LiveRepository?> { null }

/** The channel lists loaded so far, keyed by preset id. Empty when Live TV is not available. */
@Composable
fun rememberLiveLoads(): State<Map<String, PlaylistLoad>> {
    val empty = remember { MutableStateFlow<Map<String, PlaylistLoad>>(emptyMap()) }
    return (LocalLive.current?.state ?: empty).collectAsState()
}
