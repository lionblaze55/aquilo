/*
 * Main-screen cards: alert banner, hourly forecast chart, 2-hour precipitation, 10-day list,
 * radar shortcut and footer. The hourly chart lays out its text and icons once per size
 * (drawWithCache) and only stamps them while drawing; keep heavy work out of the draw blocks.
 */
package io.github.lionblaze55.aquilo.ui

import io.github.lionblaze55.aquilo.data.Clock
import androidx.compose.ui.draw.drawWithCache

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.services.WeatherAlerts
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.IconKind
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WEATHER_MODELS
import io.github.lionblaze55.aquilo.data.WeatherBundle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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

/** Stamps a cached weather icon centred on [center], [sizePx] square. */
fun DrawScope.drawIcon(kind: IconKind, center: Offset, sizePx: Float) {
    val img = IconCache.get(kind, sizePx.toInt())
    drawImage(img, topLeft = Offset(center.x - img.width / 2f, center.y - img.height / 2f))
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

// ------------------------------------------------------------------ Alerts

/** The orange alert banner at the top of the page when there's an active weather alert. */
@Composable
fun AlertBanner(b: WeatherBundle, f: Fmt, is24h: Boolean, onClick: () -> Unit) {
    val a = b.alerts.first()
    val color = when (WeatherAlerts.severityRank(a.severity)) { 4 -> Color(0xFFD93A3A); 3 -> Color(0xFFE8663A); 2 -> Color(0xFFE6A23C); else -> Color(0xFFD9B93C) }
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(color.copy(alpha = 0.85f)).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Warning, null, tint = Color.White, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(a.event, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val until = if (a.expires > 0) "Until ${dayLabel(b, b.localDate(a.expires))} ${Summary.timeLabel(b, a.expires, is24h)}" else a.sender
            val more = if (b.alerts.size > 1) " · ${b.alerts.size - 1} more" else ""
            Text(until + more, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White)
    }
}

// ------------------------------------------------------------------ Hourly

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
 * Used by the hourly card and the day details screen.
 */
@Composable
fun HourlyStrip(b: WeatherBundle, f: Fmt, is24h: Boolean, hours: List<HourlyPoint>, showNow: Boolean) {
    val slots = remember(b, hours) { buildSlots(b, hours) }
    val measurer = rememberTextMeasurer()
    val colW = 60.dp
    Box(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        // Everything is laid out once per size (curve, text, icons); each frame only stamps it,
        // and the chart has its own layer so scrolling it sideways is just a move.
        androidx.compose.foundation.layout.Spacer(Modifier.width(colW * slots.size).height(176.dp).graphicsLayer().drawWithCache {
            val cw = colW.toPx()
            val temps = slots.map { f.tempValue(it.temp) }
            val min = temps.minOrNull() ?: 0; val max = temps.maxOrNull() ?: 0
            val range = (max - min).coerceAtLeast(4)
            val top = 104.dp.toPx(); val bot = 128.dp.toPx()
            fun y(i: Int) = bot - (temps[i] - min).toFloat() / range * (bot - top)
            fun x(i: Int) = i * cw + cw / 2
            val path = Path().apply {
                if (slots.isNotEmpty()) {
                    moveTo(0f, y(0)); lineTo(x(0), y(0))
                    for (i in 1 until slots.size) { val mx = (x(i - 1) + x(i)) / 2; cubicTo(mx, y(i - 1), mx, y(i), x(i), y(i)) }
                    lineTo(size.width, y(slots.size - 1))
                }
            }
            val labelStyle = TextStyle(color = TextDim, fontSize = 13.sp)
            val nowStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            val tempStyle = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            val sunStyle = TextStyle(color = Color(0xFFFFE08A), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            val wetStyle = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            val dryStyle = TextStyle(color = TextFaint, fontSize = 12.sp)
            class Item(val text: androidx.compose.ui.text.TextLayoutResult, val at: Offset)
            val texts = mutableListOf<Item>()
            fun centered(t: String, cx: Float, topY: Float, st: TextStyle) { val r = measurer.measure(t, st); texts += Item(r, Offset(cx - r.size.width / 2f, topY)) }
            val iconPx = 34.dp.toPx()
            val icons = mutableListOf<Pair<androidx.compose.ui.graphics.ImageBitmap, Offset>>()
            val dots = mutableListOf<Pair<Offset, Color>>()
            val drops = mutableListOf<Pair<Offset, Color>>()
            slots.forEachIndexed { i, s ->
                val cx = x(i)
                when (s) {
                    is HourSlot -> {
                        centered(if (i == 0 && showNow) "Now" else Summary.hourLabel(b, s.time, is24h), cx, 4.dp.toPx(), if (i == 0 && showNow) nowStyle else labelStyle)
                        icons += IconCache.get(Conditions.icon(s.p.code, s.p.isDay), iconPx.toInt()) to Offset(cx - iconPx / 2, 46.dp.toPx() - iconPx / 2)
                        centered("${temps[i]}°", cx, y(i) - 26.dp.toPx(), tempStyle)
                        dots += Offset(cx, y(i)) to Color.White
                        if (s.p.precipProb >= 0) {
                            val wet = s.p.precipProb >= 20
                            drops += Offset(cx - 12.dp.toPx(), 156.dp.toPx()) to (if (wet) PrecipBlue else Color.White.copy(alpha = 0.45f))
                            val r = measurer.measure("${s.p.precipProb}%", if (wet) wetStyle else dryStyle)
                            texts += Item(r, Offset(cx - 5.dp.toPx(), 156.dp.toPx() - r.size.height / 2f))
                        }
                    }
                    is SunSlot -> {
                        centered(Summary.timeLabel(b, s.time, is24h), cx, 4.dp.toPx(), labelStyle)
                        icons += IconCache.get(if (s.rise) IconKind.SUNRISE else IconKind.SUNSET, iconPx.toInt()) to Offset(cx - iconPx / 2, 46.dp.toPx() - iconPx / 2)
                        centered(if (s.rise) "Sunrise" else "Sunset", cx, y(i) - 24.dp.toPx(), sunStyle)
                        dots += Offset(cx, y(i)) to Color(0xFFFFE08A)
                    }
                }
            }
            val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            val dotR = 3.dp.toPx(); val dropH = 10.dp.toPx()
            onDrawBehind {
                if (slots.isEmpty()) return@onDrawBehind
                drawPath(path, Color.White.copy(alpha = 0.45f), style = stroke)
                icons.forEach { (img, at) -> drawImage(img, topLeft = at) }
                texts.forEach { drawText(it.text, topLeft = it.at) }
                dots.forEach { (at, c) -> drawCircle(c, dotR, at) }
                drops.forEach { (at, c) -> drawDrop(at.x, at.y, dropH, c) }
            }
        })
    }
}

// ------------------------------------------------------------------ Nowcast (next 2 hours)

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

// ------------------------------------------------------------------ Daily

/** The 10-day forecast card. Tapping a day opens its details. */
@Composable
fun DailyCard(b: WeatherBundle, f: Fmt, onClick: (Int) -> Unit) {
    val days = b.forecastDays.take(10)
    GlassCard(padding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 8.dp)) {
        CardTitle("${days.size}-day forecast")
        days.forEachIndexed { i, d ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onClick(b.todayIndex + i) }.height(50.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(dayLabel(b, d.date), color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.width(54.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (d.precipProbMax >= 10) {
                        Canvas(Modifier.size(12.dp)) { drawDrop(size.width / 2, size.height / 2, size.height, PrecipBlue) }
                        // White like the hourly row, so it reads on any sky; the drop carries the blue.
                        Text("${d.precipProbMax}%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 3.dp))
                    }
                }
                WeatherIcon(Conditions.icon(d.code, true), Modifier.size(32.dp))
                Spacer(Modifier.width(6.dp))
                WeatherIcon(Conditions.icon(d.nightCode, false), Modifier.size(32.dp))
                Text(f.temp(d.tMax), color = Color.White, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
                Text(f.temp(d.tMin), color = TextFaint, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
            }
        }
    }
}

// ------------------------------------------------------------------ Radar entry

/** The small radar preview card that opens the radar map. */
@Composable
fun RadarCard(onClick: () -> Unit) {
    GlassCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF16263C))) {
                val c = Offset(size.width / 2, size.height / 2)
                for (r in 1..3) drawCircle(Color.White.copy(alpha = 0.18f), size.width * 0.16f * r, c, style = Stroke(1.dp.toPx()))
                drawCircle(Color(0xFF52D273).copy(alpha = 0.75f), size.width * 0.2f, Offset(size.width * 0.38f, size.height * 0.4f))
                drawCircle(Color(0xFFF5D04B).copy(alpha = 0.8f), size.width * 0.1f, Offset(size.width * 0.42f, size.height * 0.42f))
                drawCircle(Color(0xFF3D8BFF).copy(alpha = 0.7f), size.width * 0.14f, Offset(size.width * 0.66f, size.height * 0.64f))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("Radar & satellite map", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text("Live precipitation radar and satellite imagery", color = TextDim, fontSize = 13.sp)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextDim)
        }
    }
}

// ------------------------------------------------------------------ Footer

/** Credits and update time at the bottom of the page. */
@Composable
fun Footer(b: WeatherBundle, is24h: Boolean) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Weather data by Open-Meteo.com", color = TextDim, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/")))
            }.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        val sources = buildList {
            add(WEATHER_MODELS[b.model]?.substringBefore(" (") ?: b.model)
            if (b.alerts.isNotEmpty() || WeatherAlerts.covers(b.place)) add("alerts: NWS")
        }.joinToString(" · ")
        Text(sources, color = TextFaint, fontSize = 12.sp)
        Text("Updated ${dayLabel(b, b.localDate(b.fetchedAt / 1000))} ${Summary.timeLabel(b, b.fetchedAt / 1000, is24h)}", color = TextFaint, fontSize = 12.sp)
    }
}

@Suppress("unused")
private val dateFmt = DateTimeFormatter.ofPattern("MMM d")
