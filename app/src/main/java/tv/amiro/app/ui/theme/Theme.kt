package tv.amiro.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object AmiroColors {
    val Accent = Color(0xFF00B4D8)
    val Background = Color(0xFF0B0F14)
    val Surface = Color(0xFF151B23)
    val SurfaceHigh = Color(0xFF1E2631)
    val TextPrimary = Color(0xFFF2F5F8)
    val TextSecondary = Color(0xFF9AA6B2)
    val Danger = Color(0xFFFF6B6B)
}

@Composable
fun AmiroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AmiroColors.Accent,
            onPrimary = Color.Black,
            background = AmiroColors.Background,
            onBackground = AmiroColors.TextPrimary,
            surface = AmiroColors.Surface,
            onSurface = AmiroColors.TextPrimary,
            surfaceVariant = AmiroColors.SurfaceHigh,
            onSurfaceVariant = AmiroColors.TextSecondary,
            border = AmiroColors.Accent,
            error = AmiroColors.Danger,
        ),
        content = content,
    )
}
