package tv.amiro.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tv.amiro.app.ui.components.Button
import androidx.tv.material3.MaterialTheme
import tv.amiro.app.ui.components.OutlinedButton
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import tv.amiro.app.ui.theme.AmiroColors
import tv.amiro.core.model.WatchEntry

@Composable
fun HeroBanner(
    entry: WatchEntry,
    siteName: String,
    resumeModifier: Modifier,
    openSiteModifier: Modifier,
    onResume: () -> Unit,
    onOpenSite: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(340.dp)) {
        if (entry.imageUrl != null) {
            AsyncImage(entry.imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(AmiroColors.Background, AmiroColors.Background.copy(alpha = 0.75f), Color.Transparent)),
            ),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, AmiroColors.Background), startY = 200f)))
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 48.dp).widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("CONTINUE WATCHING  ·  $siteName", color = AmiroColors.Accent, style = MaterialTheme.typography.labelLarge)
            Text(
                entry.title, color = AmiroColors.TextPrimary, style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onResume, modifier = resumeModifier) { Text("Resume") }
                OutlinedButton(onClick = onOpenSite, modifier = openSiteModifier) { Text("Open site") }
            }
        }
    }
}
