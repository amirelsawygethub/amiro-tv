package tv.amiro.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

val Teal = Color(0xFF00B4D8)
val Background = Color(0xFF0B0F14)
val Surface = Color(0xFF151B23)

@Composable
fun AmiroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Teal,
            onPrimary = Color.Black,
            background = Background,
            onBackground = Color.White,
            surface = Surface,
            onSurface = Color.White,
        ),
        content = content,
    )
}
