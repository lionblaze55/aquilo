/*
 * Small things several cards and screens draw or write.
 */
package io.github.lionblaze55.aquilo.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import io.github.lionblaze55.aquilo.data.WeatherBundle
import java.time.LocalDate
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

/** Colour for precipitation chances and amounts. */
val PrecipBlue = Color(0xFF8CCBFF)

/** "Today", "Tomorrow" or the weekday name for a date in the place's time zone. */
fun dayLabel(b: WeatherBundle, date: LocalDate): String = when (date) {
    b.today -> "Today"
    b.today.plusDays(1) -> "Tomorrow"
    else -> date.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.getDefault())
}

/** Draws [text] centred horizontally on [cx], with its top at [top]. */
fun DrawScope.drawCentered(m: TextMeasurer, text: String, cx: Float, top: Float, style: TextStyle) {
    val r = m.measure(text, style)
    drawText(r, topLeft = Offset(cx - r.size.width / 2f, top))
}

/** A small raindrop shape, [h] tall, centred on ([cx], [cy]). */
fun DrawScope.drawDrop(cx: Float, cy: Float, h: Float, color: Color) {
    val p = Path().apply {
        moveTo(cx, cy - h * 0.55f)
        cubicTo(cx + h * 0.1f, cy - h * 0.3f, cx + h * 0.38f, cy, cx + h * 0.38f, cy + h * 0.14f)
        cubicTo(cx + h * 0.38f, cy + h * 0.38f, cx + h * 0.2f, cy + h * 0.5f, cx, cy + h * 0.5f)
        cubicTo(cx - h * 0.2f, cy + h * 0.5f, cx - h * 0.38f, cy + h * 0.38f, cx - h * 0.38f, cy + h * 0.14f)
        cubicTo(cx - h * 0.38f, cy, cx - h * 0.1f, cy - h * 0.3f, cx, cy - h * 0.55f)
        close()
    }
    drawPath(p, color)
}

/** Soft shadow behind large white text on the sky. */
val HeaderShadow = Shadow(Color(0x40000000), Offset(0f, 2f), 10f)
