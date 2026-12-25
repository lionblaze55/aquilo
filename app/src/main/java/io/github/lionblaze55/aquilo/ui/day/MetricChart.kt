/*
 * The chart on the day page that can show any weather value. To add one, add a line to [Metric].
 */
package io.github.lionblaze55.aquilo.ui.day

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.PrecipBlue
import io.github.lionblaze55.aquilo.ui.TextFaint
import kotlin.math.roundToInt

/**
 * What the chart can show. [value] is the height on the chart and [text] what's written when you
 * touch it. [fromZero] starts the chart at 0 instead of just under the lowest value, and [max] is
 * the top of the chart if it's always the same.
 */
private enum class Metric(
    val label: String, val color: Color, val fromZero: Boolean = false, val max: Double? = null,
    val value: (HourlyPoint, Fmt) -> Double, val text: (HourlyPoint, Fmt) -> String,
) {
    TEMP("Temperature", Color(0xFFFFC46B), value = { h, f -> f.tempValue(h.temp).toDouble() }, text = { h, f -> f.temp(h.temp) }),
    FEELS("Feels like", Color(0xFFFFC46B), value = { h, f -> f.tempValue(h.feelsLike).toDouble() }, text = { h, f -> f.temp(h.feelsLike) }),
    PRECIP("Precipitation", PrecipBlue, fromZero = true, value = { h, _ -> h.precip },
        text = { h, f -> "${f.precip(h.precip)} · ${h.precipProb.coerceAtLeast(0)}%" }),
    WIND("Wind", Color(0xFF9FE3C9), fromZero = true, value = { h, _ -> h.windSpeed },
        text = { h, f -> "${f.wind(h.windSpeed)} ${Fmt.compass(h.windDir)} · gusts ${f.windValue(h.windGust)}" }),
    UV("UV index", Color(0xFFC89BFF), fromZero = true, value = { h, _ -> h.uv },
        text = { h, _ -> "${h.uv.roundToInt()} · ${Summary.uvLevel(h.uv)}" }),
    HUMIDITY("Humidity", Color(0xFF7FD3FF), fromZero = true, max = 100.0, value = { h, _ -> h.humidity.toDouble() },
        text = { h, f -> "${h.humidity}% · dew point ${f.temp(h.dewPoint)}" }),
    PRESSURE("Pressure", Color.White, value = { h, _ -> h.pressure }, text = { h, f -> f.pressure(h.pressure) }),
    VISIBILITY("Visibility", Color(0xFFD7E3F0), value = { h, _ -> h.visibility },
        text = { h, f -> if (h.visibility.isNaN()) "--" else f.dist(h.visibility) }),
    CLOUDS("Cloud cover", Color(0xFFCAD3DE), fromZero = true, max = 100.0, value = { h, _ -> h.cloudCover.toDouble() },
        text = { h, _ -> "${h.cloudCover}%" }),
}

/** A chart of one value across the day, with buttons to pick which one. */
@Composable
internal fun MetricChart(b: WeatherBundle, hours: List<HourlyPoint>, f: Fmt, is24h: Boolean) {
    var metric by remember { mutableStateOf(Metric.TEMP) }
    var touched by remember { mutableStateOf<Int?>(null) }
    // Pressure and visibility are missing for some places and days.
    val available = Metric.entries.filter { m -> hours.any { !m.value(it, f).isNaN() } }
    GlassCard {
        CardTitle("Charts")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(available) { m ->
                val on = m == metric
                Text(m.label, color = if (on) Color(0xFF1B2B44) else Color.White, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.White.copy(alpha = 0.14f))
                        .clickable { metric = m; touched = null }.padding(horizontal = 14.dp, vertical = 7.dp))
            }
        }
        val hour = touched?.let { hours.getOrNull(it) }
        Text(
            if (hour != null) "${Summary.timeLabel(b, hour.time, is24h)}  ·  ${metric.text(hour, f)}" else "Touch and drag the chart for details",
            color = if (hour != null) Color.White else TextFaint, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
        )
        Chart(b, hours, f, is24h, metric, touched) { touched = it }
    }
}

/** The chart itself, with hours along the bottom. */
@Composable
private fun Chart(b: WeatherBundle, hours: List<HourlyPoint>, f: Fmt, is24h: Boolean, metric: Metric, touched: Int?, onTouch: (Int) -> Unit) {
    val measurer = rememberTextMeasurer()
    val values = hours.map { metric.value(it, f) }.map { if (it.isNaN()) 0.0 else it }
    /** The hour under a touch at [x]. */
    fun hourAt(x: Float, width: Int) = (x / width * hours.size).toInt().coerceIn(0, hours.lastIndex)
    Canvas(
        Modifier.fillMaxWidth().height(150.dp)
            .pointerInput(hours) { detectDragGestures(onDragStart = { onTouch(hourAt(it.x,
                size.width)) }) { change, _ -> onTouch(hourAt(change.position.x, size.width)) } }
            .pointerInput(hours) { detectTapGestures { onTouch(hourAt(it.x, size.width)) } }
    ) {
        val h = size.height - 20.dp.toPx()
        val lo = if (metric.fromZero) 0.0 else values.min()
        val hi = (metric.max ?: values.max()).let { if (it - lo < 1e-6) lo + 1 else it }
        val room = (hi - lo) * 0.12
        val top = hi + room; val bottom = if (lo == 0.0) 0.0 else lo - room
        val step = size.width / values.size
        val points = values.mapIndexed { i, v -> Offset(i * step + step / 2, (h - (v - bottom) / (top - bottom) * h).toFloat()) }

        for (g in 0..3) drawLine(Color.White.copy(alpha = 0.1f), Offset(0f, h * g / 3f), Offset(size.width, h * g / 3f), 1f)
        if (metric == Metric.PRECIP) drawRain(points, hours, step, h, touched) else drawCurve(points, h, metric.color)
        touched?.let {
            drawLine(Color.White.copy(alpha = 0.6f), Offset(points[it].x, 0f), Offset(points[it].x, h), 1.dp.toPx())
            if (metric != Metric.PRECIP) drawCircle(Color.White, 4.5.dp.toPx(), points[it])
        }
        for (i in hours.indices step 6) {
            val label = measurer.measure(Summary.hourLabel(b, hours[i].time, is24h), TextStyle(color = TextFaint, fontSize = 11.sp))
            drawText(label, topLeft = Offset((points[i].x - label.size.width / 2f).coerceAtLeast(0f), h + 4.dp.toPx()))
        }
    }
}

/** Rain as bars, with a line for the chance of it. */
private fun DrawScope.drawRain(tops: List<Offset>, hours: List<HourlyPoint>, step: Float, h: Float, touched: Int?) {
    tops.forEachIndexed { i, p ->
        val bar = (h - p.y).coerceAtLeast(if (hours[i].precip > 0) 2.dp.toPx() else 0f)
        drawRoundRect(PrecipBlue.copy(alpha = if (touched == i) 1f else 0.8f), Offset(p.x - step * 0.32f, h - bar), Size(step * 0.64f, bar),
            CornerRadius(3.dp.toPx()))
    }
    val chance = Path().apply {
        tops.forEachIndexed { i, p -> (h - hours[i].precipProb.coerceAtLeast(0) / 100f * h).let { y -> if (i == 0) moveTo(p.x,
            y) else lineTo(p.x, y) } }
    }
    drawPath(chance, Color.White.copy(alpha = 0.5f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
}

/** A smooth line through the points, with a soft fill under it. */
private fun DrawScope.drawCurve(points: List<Offset>, h: Float, color: Color) {
    /** Adds the curve to a path that has reached the first point. */
    fun Path.curve() = points.zipWithNext { a, b -> val middle = (a.x + b.x) / 2; cubicTo(middle, a.y, middle, b.y, b.x, b.y) }
    val line = Path().apply { moveTo(points[0].x, points[0].y); curve() }
    val area = Path().apply { moveTo(points[0].x, h); lineTo(points[0].x, points[0].y); curve(); lineTo(points.last().x, h); close() }
    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.02f)), 0f, h))
    drawPath(line, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
}
