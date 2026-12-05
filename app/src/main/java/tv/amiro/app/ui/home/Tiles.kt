package tv.amiro.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import tv.amiro.app.ui.components.touchable
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.core.model.Site
import tv.amiro.core.model.WatchEntry
import kotlin.math.abs

private val TileWidth = 240.dp
private val TileShape = RoundedCornerShape(10.dp)

@Composable
private fun AmiroCard(modifier: Modifier, onClick: () -> Unit, onLongClick: (() -> Unit)?, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.touchable(onClick, onLongClick).width(TileWidth).aspectRatio(16f / 9f),
        shape = CardDefaults.shape(TileShape),
        scale = CardDefaults.scale(focusedScale = 1.1f),
        border = CardDefaults.border(focusedBorder = Border(BorderStroke(3.dp, AmiroColors.Accent), shape = TileShape)),
        colors = CardDefaults.colors(containerColor = AmiroColors.Surface),
    ) { Box(Modifier.fillMaxSize()) { content() } }
}

/** Deterministic two-colour gradient per name, so sites without artwork still look distinct. */
private fun brushFor(name: String): Brush {
    val palette = listOf(0xFF0077B6, 0xFF6A4C93, 0xFF2A9D8F, 0xFFE76F51, 0xFF457B9D, 0xFF8338EC, 0xFF3A86FF, 0xFFD62828)
    val h = abs(name.hashCode())
    return Brush.linearGradient(listOf(Color(palette[h % palette.size]), Color(palette[(h / 7 + 3) % palette.size]).copy(alpha = 0.7f)))
}

@Composable
private fun Monogram(name: String) {
    Box(Modifier.fillMaxSize().background(brushFor(name)), contentAlignment = Alignment.Center) {
        Text(
            name.trim().removePrefix("www.").take(1).uppercase(),
            color = Color.White.copy(alpha = 0.9f), fontSize = 56.sp, fontWeight = FontWeight.Black,
        )
    }
}

@Composable
private fun BottomLabel(text: String, sub: String? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, color = AmiroColors.TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
fun SiteTile(site: Site, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    AmiroCard(modifier, onClick, onLongClick) {
        if (site.logoUrl != null) {
            Box(Modifier.fillMaxSize().background(brushFor(site.name)))
            AsyncImage(model = site.logoUrl, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(28.dp))
        } else Monogram(site.name)
        Box(Modifier.align(Alignment.BottomStart)) { BottomLabel(site.name) }
    }
}

@Composable
fun EntryTile(entry: WatchEntry, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    AmiroCard(modifier, onClick, onLongClick) {
        if (entry.imageUrl != null) {
            AsyncImage(model = entry.imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else Monogram(entry.title)
        Box(Modifier.align(Alignment.BottomStart)) { BottomLabel(entry.title) }
    }
}

@Composable
fun AddSiteTile(modifier: Modifier, onClick: () -> Unit) {
    AmiroCard(modifier, onClick, null) {
        Column(Modifier.fillMaxSize().background(AmiroColors.SurfaceHigh), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
            Text("+", color = AmiroColors.Accent, fontSize = 48.sp, fontWeight = FontWeight.Light)
            Text("Add site", color = AmiroColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
        }
    }
}
