package tv.amiro.app.browser

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import tv.amiro.app.ui.theme.Teal
import kotlin.math.roundToInt

private val CURSOR = 32.dp

/** Pointer-mode cursor drawn over the page at ([x], [y]) WebView pixels. */
@Composable
fun PointerOverlay(x: Float, y: Float) {
    val half = with(LocalDensity.current) { (CURSOR / 2).toPx() }
    Canvas(
        Modifier
            .offset { IntOffset((x - half).roundToInt(), (y - half).roundToInt()) }
            .size(CURSOR),
    ) {
        val r = size.minDimension / 2
        drawCircle(Color(0x66000000), radius = r)
        drawCircle(Teal, radius = r - 2.dp.toPx(), style = Stroke(width = 3.dp.toPx()))
        drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(r, r))
    }
}
