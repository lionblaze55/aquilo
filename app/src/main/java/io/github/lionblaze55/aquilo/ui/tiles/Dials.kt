/*
 * Small drawn instruments: a scale bar, a compass and a pressure gauge.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.drawCentered
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A coloured scale bar with a marker at [fraction] (UV, AQI). */
internal fun DrawScope.scaleBar(colors: List<Color>, fraction: Float) {
    val h = 6.dp.toPx(); val y = size.height / 2 - h / 2
    drawRoundRect(Brush.horizontalGradient(colors), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
    val x = (fraction.coerceIn(0f, 1f) * size.width).coerceIn(h, size.width - h)
    drawCircle(Color.Black.copy(alpha = 0.25f), h * 0.95f, Offset(x, size.height / 2))
    drawCircle(Color.White, h * 0.8f, Offset(x, size.height / 2))
}

/** Wind direction dial with a needle. */
@Composable
internal fun Compass(dir: Int, modifier: Modifier) {
    val m = rememberTextMeasurer()
    Canvas(modifier) {
        val r = size.minDimension / 2
        val c = center
        drawCircle(Color.White.copy(alpha = 0.25f), r - 1.dp.toPx(), c, style = Stroke(1.dp.toPx()))
        for (i in 0 until 36) {
            val a = i * 10.0 * PI / 180
            val len = if (i % 9 == 0) 6.dp.toPx() else 3.dp.toPx()
            val o = Offset(c.x + (sin(a) * (r - 2.dp.toPx())).toFloat(), c.y - (cos(a) * (r - 2.dp.toPx())).toFloat())
            val inner = Offset(c.x + (sin(a) * (r - 2.dp.toPx() - len)).toFloat(), c.y - (cos(a) * (r - 2.dp.toPx() - len)).toFloat())
            drawLine(Color.White.copy(alpha = if (i % 9 == 0) 0.8f else 0.3f), o, inner, 1.dp.toPx())
        }
        val st = TextStyle(color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
        drawCentered(m, "N", c.x, c.y - r + 8.dp.toPx(), st)
        // Arrow points where the wind blows to.
        rotate(dir + 180f, c) {
            val tip = Offset(c.x, c.y - r * 0.62f)
            val tail = Offset(c.x, c.y + r * 0.5f)
            drawLine(Color.White, tail, tip, 2.dp.toPx(), StrokeCap.Round)
            val head = Path().apply {
                moveTo(tip.x, tip.y - 3.dp.toPx())
                lineTo(tip.x - 6.dp.toPx(), tip.y + 7.dp.toPx())
                lineTo(tip.x + 6.dp.toPx(), tip.y + 7.dp.toPx())
                close()
            }
            drawPath(head, Color.White)
            drawCircle(Color.White, 3.dp.toPx(), tail)
        }
    }
}

/** Pressure dial: the reading marked on a 270° arc running from 960 to 1060 hPa. */
@Composable
internal fun PressureGauge(hpa: Double, modifier: Modifier) {
    Canvas(modifier) {
        val stroke = 7.dp.toPx()
        val r = size.minDimension / 2 - stroke
        val tl = Offset(center.x - r, center.y - r)
        val start = 135f; val sweep = 270f
        drawArc(Color.White.copy(alpha = 0.18f), start, sweep, false, tl, Size(r * 2, r * 2),
            style = Stroke(stroke, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()))))
        val frac = ((hpa - 960) / 100).toFloat().coerceIn(0f, 1f)
        val a = Math.toRadians((start + sweep * frac).toDouble())
        val p = Offset(center.x + (cos(a) * r).toFloat(), center.y + (sin(a) * r).toFloat())
        drawCircle(Color.White, stroke * 0.75f, p)
    }
}
