package tv.amiro.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import tv.amiro.app.ui.theme.Surface
import tv.amiro.app.ui.theme.Teal

val TileWidth = 240.dp
val TileHeight = 135.dp

/**
 * A 16:9 home-screen tile. Grows 10% with a teal border when focused. OK opens it; long-press OK or Menu opens [onOptions].
 * [alwaysShowTitle] keeps the title visible (site tiles); otherwise it appears only when focused.
 */
@Composable
fun Tile(
    title: String,
    imageUrl: String?,
    tag: String,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onOptions: (() -> Unit)?,
    alwaysShowTitle: Boolean,
    modifier: Modifier = Modifier,
    /** True for channel logos: shown whole and padded instead of cropped to fill the tile. */
    logo: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    Card(
        onClick = onClick,
        onLongClick = onOptions,
        modifier = modifier
            .width(TileWidth)
            .height(TileHeight)
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            .onPreviewKeyEvent {
                if (it.key == Key.Menu && onOptions != null) {
                    if (it.type == KeyEventType.KeyUp) onOptions()
                    true
                } else false
            }
            .testTag(tag),
        shape = CardDefaults.shape(RoundedCornerShape(8.dp)),
        scale = CardDefaults.scale(focusedScale = 1.1f),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Teal), shape = RoundedCornerShape(8.dp)),
        ),
        colors = CardDefaults.colors(containerColor = Surface, focusedContainerColor = Surface),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (imageUrl != null) {
                if (logo) Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF1C2733), Color(0xFF0E3A47)))))
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = if (logo) ContentScale.Fit else ContentScale.Crop,
                    modifier = if (logo) Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 14.dp, bottom = 34.dp) else Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF1C2733), Color(0xFF0E3A47)))))
            }
            if (alwaysShowTitle || focused) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        title,
                        color = Color.White,
                        fontSize = if (imageUrl == null && alwaysShowTitle) 22.sp else 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
