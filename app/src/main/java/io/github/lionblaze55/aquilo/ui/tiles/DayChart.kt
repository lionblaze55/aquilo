/*
 * The chart and time slider on a tile's page.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.ui.TextFaint
import java.time.Instant

/**
 * What a chart draws: [values] at [times], as [bars] or a line, between [lo] and [hi]. They can be
 * in any unit, since the labels come from [axis].
 *
 * [second] is an optional dashed line (gusts, dew point, chance of rain). It uses the same scale,
 * or its own when [secondRange] is set. [zero] draws a line at that value (the horizon on the sun
 * page).
 */
internal class Series(
    val times: List<Long>,
    val values: List<Double>,
    val bars: Boolean = false,
    val lo: Double,
    val hi: Double,
    val second: List<Double>? = null,
    val secondRange: ClosedFloatingPointRange<Double>? = null,
    val secondLabel: String? = null,
    val zero: Double? = null,
    val color: (Double) -> Color,
    val axis: (Double) -> String,
)

/** Turns points and values into positions on a chart [width] wide and [height] high. */
private class Scale(val s: Series, val width: Float, val height: Float) {
    /** The width of one point's column. */
    val step = width / s.times.size
    /** The middle of point [i]. */
    fun x(i: Int) = i * step + step / 2
    /** The height for value [v]. */
    fun y(v: Double) = y(v, s.lo, s.hi)
    /** The height for a value on the dashed line. */
    fun ySecond(v: Double) = s.secondRange?.let { y(v, it.start, it.endInclusive) } ?: y(v)

    /** The height for [v] on a scale from [lo] to [hi]. */
    private fun y(v: Double, lo: Double, hi: Double) = (height - ((v - lo) / (hi - lo)).coerceIn(0.0, 1.0) * height).toFloat()
}

/** Which of [n] points a touch at [x] is over. */
private fun pointAt(x: Float, width: Int, n: Int) = (x / width.coerceAtLeast(1) * n).toInt().coerceIn(0, n - 1)

/**
 * Lets a finger pick one of [n] points by tapping or dragging sideways. Dragging up or down still
 * scrolls the page.
 */
private fun Modifier.pickPoint(n: Int, onPick: (Int) -> Unit) = this
    .pointerInput(n) { detectTapGestures { onPick(pointAt(it.x, size.width, n)) } }
    .pointerInput(n) { detectHorizontalDragGestures { change, _ -> change.consume(); onPick(pointAt(change.position.x, size.width, n)) } }

/** Today's chart. Night is shaded, the time before [now] is dimmed and point [at] is marked. */
@Composable
internal fun DayChart(today: Today, series: Series, at: Int, now: Int, onPick: (Int) -> Unit) {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(180.dp).pickPoint(series.times.size, onPick)) {
        val scale = Scale(series, size.width, size.height - 20.dp.toPx())
        drawNightAndGrid(scale, today.daily.sunrise..today.daily.sunset)
        if (series.bars) drawBars(scale, at) else drawColouredLine(scale)
        drawDashedLine(scale)
        if (now > 0) drawRect(Color.Black.copy(alpha = 0.18f), Offset.Zero, Size(scale.x(now), scale.height))
        drawMarker(scale, at)
        drawLabels(scale, measurer, today)
    }
}

/** Shades the night and draws the grid lines. */
private fun DrawScope.drawNightAndGrid(c: Scale, daylight: LongRange) {
    val times = c.s.times
    val halfStep = (times.getOrNull(1)?.minus(times[0]) ?: 3600) / 2
    times.forEachIndexed { i, t ->
        if (t + halfStep !in daylight) drawRect(Color.Black.copy(alpha = 0.14f), Offset(i * c.step, 0f), Size(c.step + 0.5f, c.height))
    }
    for (g in 0..3) drawLine(Color.White.copy(alpha = 0.1f), Offset(0f, c.height * g / 3f), Offset(size.width, c.height * g / 3f), 1f)
    c.s.zero?.let { drawLine(Color.White.copy(alpha = 0.45f), Offset(0f, c.y(it)), Offset(size.width, c.y(it)), 1.dp.toPx()) }
}

/** The values as bars, the chosen one brighter. */
private fun DrawScope.drawBars(c: Scale, at: Int) = c.s.values.forEachIndexed { i, v ->
    val h = (c.height - c.y(v)).coerceAtLeast(if (v > 0) 2.dp.toPx() else 0f)
    drawRoundRect(c.s.color(v).copy(alpha = if (i == at) 1f else 0.78f), Offset(c.x(i) - c.step * 0.33f, c.height - h),
        Size(c.step * 0.66f, h), CornerRadius(3.dp.toPx()))
}

/** The values as a line, coloured point by point, with a soft fill under it. */
private fun DrawScope.drawColouredLine(c: Scale) {
    val values = c.s.values
    val area = Path().apply {
        moveTo(c.x(0), c.height)
        values.forEachIndexed { i, v -> lineTo(c.x(i), c.y(v)) }
        lineTo(c.x(values.lastIndex), c.height)
        close()
    }
    val fill = c.s.color(values.max())
    drawPath(area, Brush.verticalGradient(listOf(fill.copy(alpha = 0.3f), fill.copy(alpha = 0.02f)), 0f, c.height))
    for (i in 1 until values.size) {
        drawLine(c.s.color((values[i - 1] + values[i]) / 2), Offset(c.x(i - 1), c.y(values[i - 1])), Offset(c.x(i), c.y(values[i])),
            2.4.dp.toPx(), cap = StrokeCap.Round)
    }
}

/** The second value, if the chart has one. */
private fun DrawScope.drawDashedLine(c: Scale) {
    val values = c.s.second ?: return
    val line = Path().apply { values.forEachIndexed { i, v -> if (i == 0) moveTo(c.x(i), c.ySecond(v)) else lineTo(c.x(i), c.ySecond(v)) } }
    val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
    drawPath(line, Color.White.copy(alpha = 0.6f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = dashes))
}

/** A line at the chosen time, with a dot on the value. The sun page draws the sun itself. */
private fun DrawScope.drawMarker(c: Scale, at: Int) {
    drawLine(Color.White.copy(alpha = 0.75f), Offset(c.x(at), 0f), Offset(c.x(at), c.height), 1.dp.toPx())
    if (c.s.bars) return
    val value = c.s.values[at]
    val p = Offset(c.x(at), c.y(value))
    if (c.s.zero != null) {
        drawCircle(Color(0x55FFE08A), 13.dp.toPx(), p)
        drawCircle(c.s.color(value), 7.dp.toPx(), p)
    } else {
        drawCircle(Color.Black.copy(alpha = 0.25f), 6.5.dp.toPx(), p)
        drawCircle(Color.White, 5.dp.toPx(), p)
    }
}

/** The highest and lowest values on the right and the hours along the bottom. */
private fun DrawScope.drawLabels(c: Scale, measurer: TextMeasurer, today: Today) {
    val style = TextStyle(color = TextFaint, fontSize = 11.sp)
    val top = measurer.measure(c.s.axis(c.s.hi), style)
    drawText(top, topLeft = Offset(size.width - top.size.width - 2.dp.toPx(), 0f))
    val bottom = measurer.measure(c.s.axis(c.s.lo), style)
    drawText(bottom, topLeft = Offset(size.width - bottom.size.width - 2.dp.toPx(), c.height - bottom.size.height))
    c.s.times.forEachIndexed { i, t ->
        val local = Instant.ofEpochSecond(t).atZone(today.bundle.zone)
        if (local.minute == 0 && local.hour % 6 == 0) {
            val hour = measurer.measure(Summary.hourLabel(today.bundle, t, today.is24h), style)
            drawText(hour, topLeft = Offset((c.x(i) - hour.size.width / 2f).coerceIn(0f, size.width - hour.size.width), c.height + 4.dp.toPx()))
        }
    }
}

/** What the dashed line means. */
@Composable
internal fun DashedLegend(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(16.dp).height(8.dp)) {
            drawLine(Color.White.copy(alpha = 0.7f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
        }
        Text(label, color = TextFaint, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

/** The slider under the chart, with a small dot at the current time. */
@Composable
internal fun TimeSlider(at: Int, n: Int, now: Int, onPick: (Int) -> Unit) {
    Canvas(Modifier.fillMaxWidth().height(34.dp).padding(top = 8.dp).pickPoint(n, onPick)) {
        val middle = size.height / 2
        val thick = 4.dp.toPx()
        val x = (at + 0.5f) / n * size.width
        drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(0f, middle - thick / 2), Size(size.width, thick), CornerRadius(thick / 2))
        drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(0f, middle - thick / 2), Size(x, thick), CornerRadius(thick / 2))
        drawCircle(Color.White.copy(alpha = 0.7f), 2.5.dp.toPx(), Offset((now + 0.5f) / n * size.width, middle))
        drawCircle(Color.Black.copy(alpha = 0.25f), 11.dp.toPx(), Offset(x, middle + 1.dp.toPx()))
        drawCircle(Color.White, 10.dp.toPx(), Offset(x, middle))
    }
}
