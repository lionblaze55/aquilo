/*
 * The hourly forecast.
 */
package io.github.lionblaze55.aquilo.ui.cards

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.IconKind
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.IconCache
import io.github.lionblaze55.aquilo.ui.PrecipBlue
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.TextFaint
import io.github.lionblaze55.aquilo.ui.drawDrop

/** One column in the hourly strip: an hour, or a sunrise/sunset that falls between two hours. */
sealed interface Slot { val time: Long; val temp: Double }

/** An ordinary hour. */
data class HourSlot(val p: HourlyPoint) : Slot { override val time get() = p.time; override val temp get() = p.temp }

/** Sunrise or sunset, with the temperature interpolated between the hours either side. */
data class SunSlot(override val time: Long, val rise: Boolean, override val temp: Double) : Slot

/** The hourly strip's columns: each hour, with sunrise and sunset slotted in where they fall. */
fun buildSlots(b: WeatherBundle, hours: List<HourlyPoint>): List<Slot> {
    val out = mutableListOf<Slot>()
    hours.forEachIndexed { i, h ->
        out += HourSlot(h)
        val next = hours.getOrNull(i + 1) ?: return@forEachIndexed
        b.daily.forEach { d ->
            listOf(d.sunrise to true, d.sunset to false).forEach { (t, rise) ->
                if (t > h.time && t < next.time) {
                    out += SunSlot(t, rise, h.temp + (next.temp - h.temp) * (t - h.time).toDouble() / (next.time - h.time))
                }
            }
        }
    }
    return out
}

/** The hourly forecast card: a one-line summary and the next 24 hours. */
@Composable
fun HourlyCard(b: WeatherBundle, f: Fmt, is24h: Boolean) {
    val start = b.nowHourIndex
    val hours = remember(b) { b.hourly.drop(start).take(25) }
    GlassCard(padding = PaddingValues(top = 16.dp, bottom = 10.dp)) {
        Column(Modifier.padding(horizontal = 18.dp)) {
            CardTitle("Hourly forecast")
            Text(Summary.headline(b, f, is24h), color = Color.White, fontSize = 15.sp, lineHeight = 21.sp)
            HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 4.dp), color = Color.White.copy(alpha = 0.15f))
        }
        HourlyStrip(b, f, is24h, hours, showNow = true)
    }
}

/**
 * The scrolling hourly strip: time, icon, temperature on a smooth line, and precipitation chance.
 * Used by the hourly card and the day page.
 */
@Composable
fun HourlyStrip(b: WeatherBundle, f: Fmt, is24h: Boolean, hours: List<HourlyPoint>, showNow: Boolean) {
    val slots = remember(b, hours) { buildSlots(b, hours) }
    val measurer = rememberTextMeasurer()
    val columnWidth = 60.dp
    Box(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        // Everything is laid out once per size; each frame only stamps it. The strip has its own
        // layer, so scrolling it sideways is just a move.
        Spacer(Modifier.width(columnWidth * slots.size).height(176.dp).graphicsLayer().drawWithCache {
            val layout = StripLayout(this, measurer, columnWidth.toPx(), slots.map { f.tempValue(it.temp) })
            slots.forEachIndexed { i, slot ->
                when (slot) {
                    is HourSlot -> layout.addHour(i, slot.p, if (i == 0 && showNow) "Now" else Summary.hourLabel(b, slot.time, is24h),
                        now = i == 0 && showNow)
                    is SunSlot -> layout.addSun(i, slot.rise, Summary.timeLabel(b, slot.time, is24h))
                }
            }
            onDrawBehind { if (slots.isNotEmpty()) with(layout) { draw() } }
        })
    }
}

/** Where everything in the hourly strip goes, worked out before drawing. [temps] has one temperature per column. */
private class StripLayout(scope: CacheDrawScope, private val measurer: TextMeasurer, private val columnWidth: Float, private val temps: List<Int>) {
    private val dp = scope.density
    private val dim = TextStyle(color = TextDim, fontSize = 13.sp)
    private val bold = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    private val temperature = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    private val sun = TextStyle(color = SunYellow, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    private val wet = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    private val dry = TextStyle(color = TextFaint, fontSize = 12.sp)

    private val texts = mutableListOf<Pair<TextLayoutResult, Offset>>()
    private val icons = mutableListOf<Pair<ImageBitmap, Offset>>()
    private val dots = mutableListOf<Pair<Offset, Color>>()
    private val drops = mutableListOf<Pair<Offset, Color>>()
    private val line = Path().apply {
        if (temps.isEmpty()) return@apply
        moveTo(0f, y(0)); lineTo(x(0), y(0))
        for (i in 1 until temps.size) { val middle = (x(i - 1) + x(i)) / 2; cubicTo(middle, y(i - 1), middle, y(i), x(i), y(i)) }
        lineTo(scope.size.width, y(temps.lastIndex))
    }

    /** The middle of column [i]. */
    private fun x(i: Int) = i * columnWidth + columnWidth / 2

    /** The height of the temperature line in column [i]: between 104 dp (warmest) and 128 dp (coldest). */
    private fun y(i: Int): Float {
        val range = (temps.max() - temps.min()).coerceAtLeast(4)
        return 128 * dp - (temps[i] - temps.min()).toFloat() / range * 24 * dp
    }

    /** Adds an hour: its time, icon, temperature and chance of rain. */
    fun addHour(i: Int, p: HourlyPoint, time: String, now: Boolean) {
        text(time, i, 4 * dp, if (now) bold else dim)
        icon(Conditions.icon(p.code, p.isDay), i)
        text("${temps[i]}°", i, y(i) - 26 * dp, temperature)
        dots += Offset(x(i), y(i)) to Color.White
        if (p.precipProb < 0) return
        val isWet = p.precipProb >= 20
        drops += Offset(x(i) - 12 * dp, 156 * dp) to (if (isWet) PrecipBlue else Color.White.copy(alpha = 0.45f))
        val chance = measurer.measure("${p.precipProb}%", if (isWet) wet else dry)
        texts += chance to Offset(x(i) - 5 * dp, 156 * dp - chance.size.height / 2f)
    }

    /** Adds a sunrise or sunset. */
    fun addSun(i: Int, rise: Boolean, time: String) {
        text(time, i, 4 * dp, dim)
        icon(if (rise) IconKind.SUNRISE else IconKind.SUNSET, i)
        text(if (rise) "Sunrise" else "Sunset", i, y(i) - 24 * dp, sun)
        dots += Offset(x(i), y(i)) to SunYellow
    }

    /** Adds text in the middle of a column. */
    private fun text(text: String, i: Int, top: Float, style: TextStyle) {
        val t = measurer.measure(text, style)
        texts += t to Offset(x(i) - t.size.width / 2f, top)
    }

    /** Adds a weather icon to a column. */
    private fun icon(kind: IconKind, i: Int) {
        val px = 34 * dp
        icons += IconCache.get(kind, px.toInt()) to Offset(x(i) - px / 2, 46 * dp - px / 2)
    }

    /** Draws it all. */
    fun DrawScope.draw() {
        drawPath(line, Color.White.copy(alpha = 0.45f), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
        icons.forEach { (image, at) -> drawImage(image, topLeft = at) }
        texts.forEach { (text, at) -> drawText(text, topLeft = at) }
        dots.forEach { (at, color) -> drawCircle(color, 3.dp.toPx(), at) }
        drops.forEach { (at, color) -> drawDrop(at.x, at.y, 10.dp.toPx(), color) }
    }
}

/** Sunrise and sunset in the strip. */
private val SunYellow = Color(0xFFFFE08A)
