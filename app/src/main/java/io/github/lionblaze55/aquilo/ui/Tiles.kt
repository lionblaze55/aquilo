/*
 * Detail tiles (UV, humidity, wind, pressure...), sunrise/sunset, moon, air quality and pollen cards.
 */
package io.github.lionblaze55.aquilo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.AqiScale
import io.github.lionblaze55.aquilo.data.Astronomy
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.PressureUnit
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val UvColors = listOf(Color(0xFF55C46B), Color(0xFFF2D43D), Color(0xFFF59A3B), Color(0xFFE8453C), Color(0xFFA35BD6))
/** Colours for the AQI levels, good to hazardous. */
val AqiColors = listOf(Color(0xFF4CC46A), Color(0xFFF2D03B), Color(0xFFF5973A), Color(0xFFE8453C), Color(0xFF9C4FC9), Color(0xFF8A2442))

/** A half-width detail tile with a title. */
@Composable
private fun Tile(title: String, modifier: Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    // Grows with large font sizes instead of clipping; rows give both tiles the same height.
    GlassCard(modifier.heightIn(min = 180.dp).fillMaxHeight(), onClick = onClick, padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            // A small chevron says the tile opens a page of its own.
            if (onClick != null) Text("›", color = TextFaint, fontSize = 18.sp)
        }
        Spacer(Modifier.height(6.dp))
        content()
    }
}

/** The large value in a tile, with an optional unit. */
@Composable
private fun BigValue(text: String, unit: String? = null) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(text, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Normal, lineHeight = 36.sp)
        if (unit != null) Text(unit, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(start = 4.dp, bottom = 5.dp))
    }
}

/** The explanation line at the bottom of a tile. */
@Composable
private fun ColumnScope.Footnote(text: String) {
    Spacer(Modifier.weight(1f))
    Text(text, color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
}

/** A coloured scale bar with a marker at [fraction] (UV, AQI). */
private fun DrawScope.scaleBar(colors: List<Color>, fraction: Float) {
    val h = 6.dp.toPx(); val y = size.height / 2 - h / 2
    drawRoundRect(Brush.horizontalGradient(colors), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
    val x = (fraction.coerceIn(0f, 1f) * size.width).coerceIn(h, size.width - h)
    drawCircle(Color.Black.copy(alpha = 0.25f), h * 0.95f, Offset(x, size.height / 2))
    drawCircle(Color.White, h * 0.8f, Offset(x, size.height / 2))
}

/**
 * The grid of detail tiles: UV index, humidity, wind, feels like and the rest. Tapping a tile
 * calls [onOpen] with its full page (see DetailPages.kt).
 */
@Composable
fun DetailTiles(b: WeatherBundle, f: Fmt, onOpen: (Detail) -> Unit = {}) {
    val c = b.current
    val now = System.currentTimeMillis() / 1000
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("UV index", Modifier.weight(1f), { onOpen(Detail.UV) }) {
                BigValue(c.uv.roundToInt().toString())
                Text(Summary.uvLevel(c.uv), color = Color.White, fontSize = 16.sp)
                Canvas(Modifier.fillMaxWidth().height(18.dp).padding(top = 4.dp)) { scaleBar(UvColors, (c.uv / 11).toFloat()) }
                // Only a peak that is still to come is mentioned.
                val uvAhead = b.todayAhead()?.uvMax ?: c.uv
                Footnote(Summary.uvAdvice(uvAhead).let { if (uvAhead > c.uv + 1) "Peaks at ${uvAhead.roundToInt()} later today. $it" else it })
            }
            Tile("Humidity", Modifier.weight(1f), { onOpen(Detail.HUMIDITY) }) {
                BigValue("${c.humidity}", "%")
                Canvas(Modifier.fillMaxWidth().height(18.dp).padding(top = 6.dp)) {
                    val n = 10; val gap = 3.dp.toPx(); val w = (size.width - gap * (n - 1)) / n
                    for (i in 0 until n) {
                        val on = (i + 1) * 10 <= c.humidity + 5
                        drawRoundRect(if (on) PrecipBlue else Color.White.copy(alpha = 0.18f), Offset(i * (w + gap), 0f), Size(w, size.height), CornerRadius(3.dp.toPx()))
                    }
                }
                Footnote(Summary.humidityText(c, f))
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Wind", Modifier.weight(1f), { onOpen(Detail.WIND) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.windValue(c.windSpeed), color = Color.White, fontSize = 32.sp, lineHeight = 36.sp)
                        Text(f.windUnitLabel(), color = Color.White, fontSize = 14.sp)
                    }
                    Compass(c.windDir, Modifier.size(70.dp))
                }
                Footnote("From ${Fmt.compass(c.windDir)}. Gusts up to ${f.wind(c.windGust)}.")
            }
            Tile("Feels like", Modifier.weight(1f), { onOpen(Detail.FEELS) }) {
                BigValue(f.temp(c.feelsLike))
                Text("Actual ${f.temp(c.temp)}", color = Color.White, fontSize = 15.sp)
                Footnote(Summary.feelsText(c))
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Pressure", Modifier.weight(1f), { onOpen(Detail.PRESSURE) }) {
                val past = b.hourly.lastOrNull { it.time <= now - 3 * 3600 }?.pressure ?: Double.NaN
                val trend = when {
                    past.isNaN() -> ""
                    c.pressure - past > 1 -> "Rising"
                    past - c.pressure > 1 -> "Falling"
                    else -> "Steady"
                }
                Box(Modifier.fillMaxWidth().height(112.dp), contentAlignment = Alignment.Center) {
                    PressureGauge(c.pressure, Modifier.size(112.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(f.pressureValue(c.pressure), color = Color.White, fontSize = 22.sp)
                        Text(f.s.pressureUnit.label, color = TextDim, fontSize = 12.sp)
                    }
                }
                if (trend.isNotEmpty()) Text(trend, color = TextDim, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            Tile("Visibility", Modifier.weight(1f), { onOpen(Detail.VISIBILITY) }) {
                if (c.visibility.isNaN()) BigValue("--") else BigValue(f.distValue(c.visibility), f.s.distUnit.label)
                Footnote(Summary.visibilityText(c.visibility))
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Precipitation", Modifier.weight(1f), { onOpen(Detail.PRECIP) }) {
                val past = b.hourly.filter { it.time in (now - 86400)..now }.sumOf { it.precip }
                val next = b.hourly.filter { it.time in now..(now + 86400) }.sumOf { it.precip }
                BigValue(f.precip(past))
                Text("in last 24 h", color = Color.White, fontSize = 15.sp)
                Footnote(if (next >= 0.1) "${f.precip(next)} expected in the next 24 h." else "None expected in the next 24 h.")
            }
            Tile(if (b.todayDaily?.sunshineSec?.isNaN() == false) "Sunshine" else "Cloud cover", Modifier.weight(1f), { onOpen(Detail.SUNSHINE) }) {
                val d = b.todayDaily
                if (d != null && !d.sunshineSec.isNaN()) {
                    val hrs = d.sunshineSec / 3600
                    BigValue(String.format(Locale.getDefault(), "%.1f", hrs), "h")
                    val frac = if (d.daylightSec > 0) (d.sunshineSec / d.daylightSec).toFloat() else 0f
                    Canvas(Modifier.fillMaxWidth().height(18.dp).padding(top = 6.dp)) { scaleBar(listOf(Color(0xFF9BA7B6), Color(0xFFFFD25E)), frac) }
                    Footnote("Of ${String.format(Locale.getDefault(), "%.1f", d.daylightSec / 3600)} h of daylight. Cloud cover now ${c.cloudCover}%.")
                } else {
                    BigValue("${c.cloudCover}", "%")
                    Footnote(when { c.cloudCover < 20 -> "Clear skies."; c.cloudCover < 60 -> "Some clouds."; else -> "Mostly cloudy." })
                }
            }
        }
    }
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
        drawArc(Color.White.copy(alpha = 0.18f), start, sweep, false, tl, Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()))))
        val frac = ((hpa - 960) / 100).toFloat().coerceIn(0f, 1f)
        val a = Math.toRadians((start + sweep * frac).toDouble())
        val p = Offset(center.x + (cos(a) * r).toFloat(), center.y + (sin(a) * r).toFloat())
        drawCircle(Color.White, stroke * 0.75f, p)
    }
}

// ------------------------------------------------------------------ Sun

/** Sunrise and sunset with the sun's arc across the day. */
@Composable
fun SunCard(b: WeatherBundle, is24h: Boolean, onClick: (() -> Unit)? = null) {
    val d = b.todayDaily ?: return
    val y = b.yesterdayDaily
    val now = System.currentTimeMillis() / 1000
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

// ------------------------------------------------------------------ Moon

/** A flat moon phase icon: dark disc with the lit part on top. */
fun DrawScope.drawMoonPhase(phase: Double, center: Offset, r: Float) {
    drawCircle(Color(0xFF3A3F4B), r, center)
    val t = cos(2 * PI * phase).toFloat()
    val waning = phase > 0.5
    val lit = Path().apply {
        moveTo(center.x, center.y - r)
        arcTo(Rect(center, r), -90f, 180f, false)
        val rx = r * abs(t)
        arcTo(Rect(center.x - rx, center.y - r, center.x + rx, center.y + r), 90f, if (t > 0) -180f else 180f, false)
        close()
    }
    withTransform({ if (waning) scale(-1f, 1f, center) }) {
        drawPath(lit, Brush.radialGradient(listOf(Color(0xFFFFF9E3), Color(0xFFE8DDB5)), center, r))
    }
    drawCircle(Color.White.copy(alpha = 0.12f), r, center, style = Stroke(1.dp.toPx()))
}

/**
 * The Moon card: tonight's moon, its phase, moonrise and moonset. Tapping it opens the moon view,
 * or in Moon mode scrolls back up to the moon.
 */
@Composable
fun MoonCard(b: WeatherBundle, is24h: Boolean, onClick: (() -> Unit)? = null) {
    val today = b.todayDaily ?: return
    val data = remember(b.fetchedAt, today.date) {
        val nowMs = System.currentTimeMillis()
        val ill = Astronomy.moonIllumination(nowMs)
        val dayStart = today.date.atStartOfDay(b.zone).toEpochSecond()
        val times = Astronomy.moonTimes(dayStart, b.place.lat, b.place.lon)
        val full = Astronomy.nextPhase(nowMs / 1000, 0.5)
        val new = Astronomy.nextPhase(nowMs / 1000, 0.0)
        listOf(ill, times, full, new)
    }
    val ill = data[0] as Astronomy.MoonIllumination
    @Suppress("UNCHECKED_CAST") val times = data[1] as Pair<Long?, Long?>
    val full = data[2] as Long; val new = data[3] as Long
    val df = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    GlassCard(onClick = onClick) {
        CardTitle("Moon")
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Looks like the moon would outside right now: crisp at night, pale and blended into the sky by day.
            val daylight = remember(b.fetchedAt, System.currentTimeMillis() / 300_000) { moonDaylight(System.currentTimeMillis(), b.place.lat, b.place.lon) }
            Canvas(Modifier.size(76.dp)) { drawRealMoon(ill.phase.toFloat(), center, size.minDimension / 2f, glow = 0f, daylight = daylight) }
            Column(Modifier.padding(start = 18.dp)) {
                Text(Astronomy.phaseName(ill.phase), color = Color.White, fontSize = 19.sp)
                Text("Illumination ${(ill.fraction * 100).roundToInt()}%", color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            MoonStat("Moonrise", times.first?.let { Summary.timeLabel(b, it, is24h) } ?: "—", Modifier.weight(1f))
            MoonStat("Moonset", times.second?.let { Summary.timeLabel(b, it, is24h) } ?: "—", Modifier.weight(1f))
            MoonStat("Full moon", df.format(Instant.ofEpochSecond(full).atZone(b.zone)), Modifier.weight(1f))
            MoonStat("New moon", df.format(Instant.ofEpochSecond(new).atZone(b.zone)), Modifier.weight(1f))
        }
    }
}

/** A label and value in the Moon card. */
@Composable
private fun MoonStat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = TextDim, fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

// ------------------------------------------------------------------ Air quality

/** The air quality card: index, level, advice and the main pollutants. */
@Composable
fun AirQualityCard(b: WeatherBundle, s: AppSettings, onClick: (() -> Unit)? = null) {
    val air = b.air ?: return
    val useUs = s.aqiScale == AqiScale.US && air.usAqi != null || air.euAqi == null
    val value = (if (useUs) air.usAqi else air.euAqi) ?: return
    val scale = if (useUs) AqiScale.US else AqiScale.EU
    val (cat, level) = Summary.aqiCategory(value, scale)
    val max = if (useUs) 300f else 120f
    val series = (if (useUs) air.hourlyUs else air.hourlyEu).filter { it.first >= System.currentTimeMillis() / 1000 - 3600 }.take(24)
    GlassCard(onClick = onClick) {
        CardTitle("Air quality", trailing = {
            Text(scale.label, color = TextFaint, fontSize = 12.sp)
            if (onClick != null) Text("  ›", color = TextFaint, fontSize = 18.sp)
        })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$value", color = Color.White, fontSize = 34.sp)
            Column(Modifier.padding(start = 14.dp)) {
                Text(cat, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(AqiColors[level], 8)
                    Text(Summary.aqiAdvice(level), color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp), maxLines = 2)
                }
            }
        }
        Canvas(Modifier.fillMaxWidth().height(20.dp).padding(vertical = 4.dp)) { scaleBar(AqiColors, value / max) }
        Spacer(Modifier.height(10.dp))
        val pollutants = listOf("PM2.5" to air.pm25, "PM10" to air.pm10, "O₃" to air.ozone, "NO₂" to air.no2, "SO₂" to air.so2, "CO" to air.co)
            .filter { it.second != null }
        pollutants.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                row.forEach { (name, v) ->
                    Column(Modifier.weight(1f)) {
                        Text(name, color = TextDim, fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${v!!.roundToInt()}", color = Color.White, fontSize = 17.sp)
                            Text(" µg/m³", color = TextFaint, fontSize = 11.sp, modifier = Modifier.padding(bottom = 2.dp))
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (series.size > 6) {
            Text("Next 24 hours", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
            Canvas(Modifier.fillMaxWidth().height(44.dp)) {
                val bw = size.width / series.size
                val top = series.maxOf { it.second }.coerceAtLeast(if (useUs) 100 else 40).toFloat()
                series.forEachIndexed { i, (_, v) ->
                    val h = (v / top * size.height).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(AqiColors[Summary.aqiCategory(v, scale).second], Offset(i * bw + bw * 0.18f, size.height - h), Size(bw * 0.64f, h), CornerRadius(2.dp.toPx()))
                }
            }
        }
    }
}

/** The pollen card: each pollen type with its level. */
@Composable
fun PollenCard(b: WeatherBundle) {
    val pollen = b.air?.pollen ?: return
    if (pollen.isEmpty()) return
    GlassCard {
        CardTitle("Pollen")
        pollen.forEach { (type, v) ->
            val (label, lvl) = Summary.pollenLevel(type, v)
            Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(type, color = Color.White, fontSize = 15.sp, modifier = Modifier.width(90.dp))
                Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (i in 1..3) {
                        val on = i <= lvl
                        Canvas(Modifier.weight(1f).height(6.dp)) {
                            drawRoundRect(if (on) listOf(AqiColors[0], AqiColors[1], AqiColors[3])[lvl - 1] else Color.White.copy(alpha = 0.18f), cornerRadius = CornerRadius(3.dp.toPx()))
                        }
                    }
                }
                Text(label, color = TextDim, fontSize = 13.sp, modifier = Modifier.width(76.dp).padding(start = 12.dp))
            }
        }
    }
}
