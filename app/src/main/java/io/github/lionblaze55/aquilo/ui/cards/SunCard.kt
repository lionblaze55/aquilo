/*
 * The sunrise and sunset card.
 */
package io.github.lionblaze55.aquilo.ui.cards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.TextFaint
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Sunrise and sunset with the sun's arc across the day. */
@Composable
fun SunCard(b: WeatherBundle, is24h: Boolean, onClick: (() -> Unit)? = null) {
    val d = b.todayDaily ?: return
    val y = b.yesterdayDaily
    val now = Clock.nowSec()
    // Drawn straight in its final state: every card is built up front, so an intro animation
    // would only play off-screen at launch.
    val sweep = 1f
    GlassCard(onClick = onClick) {
        CardTitle("Sunrise & sunset", trailing = { if (onClick != null) Text("›", color = TextFaint, fontSize = 18.sp) })
        Canvas(Modifier.fillMaxWidth().height(96.dp)) {
            val horizon = size.height * 0.78f
            val amp = size.height * 0.68f
            val path = Path()
            val steps = 60
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val px = t * size.width
                val py = horizon - sin(t * PI).toFloat() * amp
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, Color.White.copy(alpha = 0.35f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
            drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, horizon), Offset(size.width, horizon), 1.dp.toPx())
            val frac = ((now - d.sunrise).toFloat() / (d.sunset - d.sunrise).coerceAtLeast(1)).coerceIn(0f, 1f) * sweep
            if (now in d.sunrise..d.sunset) {
                // filled travelled portion
                val done = Path()
                done.moveTo(0f, horizon)
                // Follow the arc through every whole step before the sun, then end exactly at the
                // sun so the edge drops straight down from it to the horizon.
                val n = (steps * frac).toInt()
                for (i in 0..n) {
                    val t = i / steps.toFloat()
                    done.lineTo(t * size.width, horizon - sin(t * PI).toFloat() * amp)
                }
                done.lineTo(frac * size.width, horizon - sin(frac * PI).toFloat() * amp)
                done.lineTo(frac * size.width, horizon); done.close()
                drawPath(done, Brush.verticalGradient(listOf(Color(0x55FFD25E), Color(0x05FFD25E)), horizon - amp, horizon))
                val sx = frac * size.width; val sy = horizon - sin(frac * PI).toFloat() * amp
                drawCircle(Color(0x55FFE08A), 14.dp.toPx(), Offset(sx, sy))
                drawCircle(Color(0xFFFFD25E), 7.dp.toPx(), Offset(sx, sy))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Sunrise", color = TextDim, fontSize = 13.sp)
                Text(if (d.noSunTimes == null) Summary.timeLabel(b, d.sunrise, is24h) else "—", color = Color.White, fontSize = 18.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Sunset", color = TextDim, fontSize = 13.sp)
                Text(if (d.noSunTimes == null) Summary.timeLabel(b, d.sunset, is24h) else "—", color = Color.White, fontSize = 18.sp)
            }
        }
        val len = d.daylightSec.toLong()
        var line = d.noSunTimes ?: "Daylight ${len / 3600}h ${(len % 3600) / 60}m"
        if (d.noSunTimes == null && y != null && y.daylightSec > 0) {
            val diff = ((d.daylightSec - y.daylightSec) / 60).roundToInt()
            line += when {
                diff > 0 -> " · ${diff}m longer than yesterday"
                diff < 0 -> " · ${-diff}m shorter than yesterday"
                else -> ""
            }
        }
        Text(line, color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
    }
}
