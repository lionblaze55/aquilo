/*
 * Rain or snow in the next two hours.
 */
package io.github.lionblaze55.aquilo.ui.cards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.PrecipBlue
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.TextFaint
import io.github.lionblaze55.aquilo.ui.drawCentered

/** Whether the 15-minute nowcast shows rain in the next two hours (so the nowcast card is worth showing). */
fun hasNowcast(b: WeatherBundle): Boolean {
    val now = Clock.nowSec()
    val pts = b.minutely.filter { it.time >= now - 900 }.take(9)
    return pts.size >= 4 && pts.any { it.precip >= 0.05 }
}

/** The two-hour rain nowcast: a bar per 15 minutes and when rain starts or stops. */
@Composable
fun NowcastCard(b: WeatherBundle, f: Fmt, is24h: Boolean) {
    val now = Clock.nowSec()
    val pts = remember(b) { b.minutely.filter { it.time >= now - 900 }.take(9) }
    if (!hasNowcast(b)) return
    val measurer = rememberTextMeasurer()
    GlassCard {
        CardTitle("Precipitation · next 2 hours")
        Summary.nowcast(b)?.let { Text(it, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(bottom = 12.dp)) }
        val maxV = maxOf(pts.maxOf { it.precip }, 1.0)
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val chartH = size.height - 22.dp.toPx()
            val bw = size.width / pts.size
            listOf(0.33f, 0.66f, 1f).forEach { g ->
                val y = chartH - chartH * g
                drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, y), Offset(size.width, y), 1f)
            }
            pts.forEachIndexed { i, p ->
                val h = (p.precip / maxV).toFloat() * chartH
                if (h > 0f) drawRoundRect(PrecipBlue, Offset(i * bw + bw * 0.2f, chartH - h), Size(bw * 0.6f, h), CornerRadius(4.dp.toPx()))
            }
            val st = TextStyle(color = TextDim, fontSize = 12.sp)
            drawCentered(measurer, "Now", bw / 2, chartH + 6.dp.toPx(), st)
            if (pts.size > 4) drawCentered(measurer, Summary.timeLabel(b, pts[4].time, is24h), 4 * bw + bw / 2, chartH + 6.dp.toPx(), st)
            drawCentered(measurer, Summary.timeLabel(b, pts.last().time, is24h), (pts.size - 1) * bw + bw / 2, chartH + 6.dp.toPx(), st)
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("15-minute nowcast", color = TextFaint, fontSize = 12.sp)
            Text("Peak ${f.precip(pts.maxOf { it.precip } * 4)}/h", color = TextFaint, fontSize = 12.sp)
        }
    }
}
