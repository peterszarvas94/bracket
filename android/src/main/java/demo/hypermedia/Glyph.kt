package demo.hypermedia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// Small, local icon vocabulary. The surrounding Material controls own size,
// interaction, accessibility roles and tint.
@Composable
fun Glyph(name: String, description: String? = null) {
    val tint = LocalContentColor.current
    Canvas(Modifier.size(24.dp).semantics {
        if (description != null) contentDescription = description
    }) {
        val u = size.width / 24
        fun point(x: Int, y: Int) = Offset(x * u, y * u)
        fun line(x: Int, y: Int, endX: Int, endY: Int) =
            drawLine(tint, point(x, y), point(endX, endY), 2 * u, StrokeCap.Round)
        fun tick() { line(7, 12, 10, 15); line(10, 15, 17, 8) }
        when (name) {
            "more" -> for (y in listOf(5, 12, 19)) drawCircle(tint, 2 * u, point(12, y))
            "menu" -> for (y in listOf(6, 12, 18)) line(3, y, 21, y)
            "chart" -> { line(5, 11, 5, 20); line(12, 4, 12, 20); line(19, 8, 19, 20) }
            "add" -> { line(4, 12, 20, 12); line(12, 4, 12, 20) }
            "back" -> {
                val x = if (layoutDirection == LayoutDirection.Rtl) 20 else 4
                line(4, 12, 20, 12); line(x, 12, 12, 4); line(x, 12, 12, 20)
            }
            "tick" -> tick()
            "check", "clock" -> {
                drawCircle(tint, 9 * u, style = Stroke(2 * u))
                if (name == "check") tick() else { line(12, 7, 12, 12); line(12, 12, 16, 15) }
            }
            else -> for (y in listOf(6, 12, 18)) {
                drawCircle(tint, 1.4f * u, point(4, y))
                line(9, y, 20, y)
            }
        }
    }
}
