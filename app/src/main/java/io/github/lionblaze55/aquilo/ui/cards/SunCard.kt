/*
 * The sunrise and sunset card.
 */
package io.github.lionblaze55.aquilo.ui.cards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.DailyPoint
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
    val now = Clock.nowSec()
    // How far along its arc the sun is (0..1), or null at night.
    val sun = if (now in d.sunrise..d.sunset) (now - d.sunrise).toFloat() / (d.sunset - d.sunrise).coerceAtLeast(1) else null
    GlassCard(onClick = onClick) {
        CardTitle("Sunrise & sunset", trailing = { if (onClick != null) Text("›", color = TextFaint, fontSize = 18.sp) })
        Canvas(Modifier.fillMaxWidth().height(96.dp)) { drawSunArc(sun) }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Sunrise", color = TextDim, fontSize = 13.sp)
                Text(if (d.noSunTimes == null) Summary.timeLabel(b, d.sunrise, is24h) else "—", color = Color.White, fontSize = 18.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Sunset", color = TextDim, fontSize = 13.sp)
                Text(if (d.noSunTimes == null) Summary.timeLabel(b, d.sunset, is24h) else "—", color = Color.White, fontSize = 18.sp)
            }
        }
        Text(d.noSunTimes ?: daylightText(d, b.yesterdayDaily), color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

/** "Daylight 9h 18m · 1m shorter than yesterday" */
private fun daylightText(today: DailyPoint, yesterday: DailyPoint?): String {
    val seconds = today.daylightSec.toLong()
    val length = "Daylight ${seconds / 3600}h ${(seconds % 3600) / 60}m"
    if (yesterday == null || yesterday.daylightSec <= 0) return length
    val minutes = ((today.daylightSec - yesterday.daylightSec) / 60).roundToInt()
    return length + when {
        minutes > 0 -> " · ${minutes}m longer than yesterday"
        minutes < 0 -> " · ${-minutes}m shorter than yesterday"
        else -> ""
    }
}

/** The sun's path over the horizon, with the part it has done filled in. [sun] is where it is (0..1). */
private fun DrawScope.drawSunArc(sun: Float?) {
    val horizon = size.height * 0.78f
    val top = size.height * 0.68f
    /** The point on the arc at [t] (0 sunrise, 1 sunset). */
    fun at(t: Float) = Offset(t * size.width, horizon - sin(t * PI).toFloat() * top)
    val steps = 60
    val arc = Path().apply { for (i in 0..steps) at(i / steps.toFloat()).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
    val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
    drawPath(arc, Color.White.copy(alpha = 0.35f), style = Stroke(1.5.dp.toPx(), pathEffect = dashes))
    drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, horizon), Offset(size.width, horizon), 1.dp.toPx())
    if (sun == null) return
    val p = at(sun)
    val done = Path().apply {
        moveTo(0f, horizon)
        for (i in 0..(steps * sun).toInt()) at(i / steps.toFloat()).let { lineTo(it.x, it.y) }
        // End exactly at the sun, so the edge drops straight down from it.
        lineTo(p.x, p.y); lineTo(p.x, horizon); close()
    }
    drawPath(done, Brush.verticalGradient(listOf(Color(0x55FFD25E), Color(0x05FFD25E)), horizon - top, horizon))
    drawCircle(Color(0x55FFE08A), 14.dp.toPx(), p)
    drawCircle(Color(0xFFFFD25E), 7.dp.toPx(), p)
}
