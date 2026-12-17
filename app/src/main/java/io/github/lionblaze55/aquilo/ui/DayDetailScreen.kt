/*
 * Details for one day, opened from the 10-day forecast: a day picker, the day's summary, day and
 * night, the hourly strip, a chart of any metric and the day's facts, over that day's sky with
 * frosted cards.
 */
package io.github.lionblaze55.aquilo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.DailyPoint
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

/** What the day details chart can show. */
private enum class Metric(val label: String) {
    TEMP("Temperature"), FEELS("Feels like"), PRECIP("Precipitation"), WIND("Wind"), UV("UV index"),
    HUMIDITY("Humidity"), PRESSURE("Pressure"), VISIBILITY("Visibility"), CLOUDS("Cloud cover"),
}

/**
 * The details for one day: a day picker, the day's summary, day and night, hourly, a chart and
 * sunrise, sunset and other facts. Opened from the 10-day forecast.
 */
@Composable
fun DayDetailScreen(b: WeatherBundle, settings: AppSettings, startIndex: Int, onBack: () -> Unit) {
    val f = remember(settings) { Fmt(settings) }
    val days = b.daily
    if (days.isEmpty()) { LaunchedEffect(Unit) { onBack() }; return }
    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, days.lastIndex)) }
    // Today counts only what's still to come (see WeatherBundle.todayAhead): its hours start now,
    // and its high, low, icons and sky describe the rest of the day, not what already happened.
    val isToday = index == b.todayIndex
    val d = (if (isToday) b.todayAhead() else null) ?: days[index]
    val dayStart = d.date.atStartOfDay(b.zone).toEpochSecond()
    val hours = remember(index, b) {
        val from = if (isToday) b.hourly.lastOrNull { it.time <= System.currentTimeMillis() / 1000 }?.time ?: dayStart else dayStart
        b.hourly.filter { it.time >= from && it.time < dayStart + 86400 }
    }
    val is24h = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val sky = Conditions.sky(if (d.dayOver) d.nightCode else d.code)
    val navBottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }

    // Frosted glass of this screen's sky for the cards, as on the main page. Cards then show the
    // sky blurred instead of letting the sun shine through them: it's softened to a dim glow
    // behind a card rather than a bright disc under the text.
    var glassImg by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var rootSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val glass = glassImg?.takeIf { rootSize.width > 0 }?.let { Glass(it, rootSize) }
    val colors = remember(sky) { skyGradient(sky, false, false) }
    Box(Modifier.fillMaxSize().onSizeChanged { rootSize = it }) {
        // A typical rate for that day: its total spread over the hours it actually rains or snows.
        val rate = remember(index, b) { hours.count { it.precip > 0.05 }.let { n -> if (n == 0) 0.0 else d.precipSum / n } }
        WeatherBackground(sky, night = d.dayOver, golden = false, animated = settings.animatedBackground, dim = { 0.35f }, precipRate = rate,
            onGlass = { glassImg = it })
        androidx.compose.runtime.CompositionLocalProvider(
            LocalCardFill provides (if (glass != null) glassTint(colors) else cardFillFor(colors)),
            LocalGlass provides glass,
        ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = navBottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.statusBarsPadding().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                    Column {
                        Text(b.place.name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                        Text("Daily details", color = TextDim, fontSize = 13.sp)
                    }
                }
            }
            item { DaySelector(b, f, index) { index = it } }
            item { DayHeader(b, d, f) }
            item { DayNightSplit(b, d, hours, f) }
            if (hours.isNotEmpty()) item {
                GlassCard(padding = PaddingValues(top = 16.dp, bottom = 8.dp)) {
                    CardTitle("Hourly", Modifier.padding(horizontal = 18.dp))
                    HourlyStrip(b, f, is24h, hours, showNow = isToday)
                }
            }
            if (hours.size > 3) item { MetricChart(b, hours, f, is24h) }
            item { DayFacts(b, d, f, is24h) }
        }
        }
    }
}

/** The row of day buttons at the top; the selected day is lit. */
@Composable
private fun DaySelector(b: WeatherBundle, f: Fmt, selected: Int, onSelect: (Int) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(Unit) { state.scrollToItem((selected - 1).coerceAtLeast(0)) }
    // Today's button shows the rest of today, like the 10-day forecast.
    val days = remember(b) { b.daily.indices.map { b.dayForDisplay(it) ?: b.daily[it] } }
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(days) { i, d ->
            val on = i == selected
            val glass = LocalGlass.current
            Box(Modifier.width(62.dp).clip(RoundedCornerShape(20.dp))) {
            // Frosted like the cards, so the sun glows softly behind a chip instead of shining through.
            if (glass != null) FrostLayer(glass, Modifier.matchParentSize())
            Column(
                Modifier.fillMaxWidth()
                    .background(if (on) Color.White.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.1f))
                    .clickable { onSelect(i) }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (d.date == b.today) "Today" else d.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()),
                    color = Color.White, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                Text("${d.date.dayOfMonth}", color = TextDim, fontSize = 12.sp)
                WeatherIcon(if (d.dayOver) Conditions.icon(d.nightCode, false) else Conditions.icon(d.code, true), Modifier.size(30.dp).padding(vertical = 2.dp))
                Text(f.temp(d.tMax), color = Color.White, fontSize = 13.sp)
                Text(f.temp(d.tMin), color = TextFaint, fontSize = 12.sp)
            }
            }
        }
    }
}

/** The selected day's date, conditions, high and low. */
@Composable
private fun DayHeader(b: WeatherBundle, d: DailyPoint, f: Fmt) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val isToday = d.date == b.today
            Text(d.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Locale.getDefault())) +
                (if (isToday) (if (d.dayOver) " · tonight" else " · rest of today") else ""), color = TextDim, fontSize = 14.sp)
            Text(if (d.dayOver) Conditions.describe(d.nightCode, false) else Conditions.describe(d.code), color = Color.White, fontSize = 26.sp, modifier = Modifier.padding(top = 4.dp))
            Text(if (d.dayOver) "Low ${f.temp(b.tonightLow() ?: d.tMin)}" else "${f.temp(d.tMax)} / ${f.temp(d.tMin)}", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(top = 2.dp))
        }
        WeatherIcon(if (d.dayOver) Conditions.icon(d.nightCode, false) else Conditions.icon(d.code, true), Modifier.size(92.dp))
    }
}

/**
 * Day and night side by side. For today, each half covers only what's still to come, and once
 * the day is over only tonight is shown, full width.
 */
@Composable
private fun DayNightSplit(b: WeatherBundle, d: DailyPoint, hours: List<HourlyPoint>, f: Fmt) {
    val dayH = hours.filter { it.time in d.sunrise..d.sunset }
    val nightH = hours.filter { it.time > d.sunset }
    val isToday = d.date == b.today
    val nightLow = if (isToday) b.tonightLow() ?: d.tMin else d.tMin
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!d.dayOver) HalfCard(if (isToday) "Rest of today" else "Day", Conditions.icon(d.code, true), Conditions.describe(d.code),
            "High ${f.temp(dayH.maxOfOrNull { it.temp }?.let { maxOf(it, if (isToday) b.current.temp else it) } ?: d.tMax)}",
            dayH.maxOfOrNull { it.precipProb } ?: d.precipProbMax, dayH.maxOfOrNull { it.windSpeed } ?: d.windMax, f, Modifier.weight(1f))
        HalfCard(if (isToday) "Tonight" else "Night", Conditions.icon(d.nightCode, false), Conditions.describe(d.nightCode, false), "Low ${f.temp(nightLow)}",
            nightH.maxOfOrNull { it.precipProb } ?: d.precipProbMax, nightH.maxOfOrNull { it.windSpeed } ?: d.windMax, f, Modifier.weight(1f))
    }
}

/** Half of the day/night split: icon, temperature, conditions, precipitation chance and wind. */
@Composable
private fun HalfCard(title: String, icon: io.github.lionblaze55.aquilo.data.IconKind, cond: String, temp: String, prob: Int, wind: Double, f: Fmt, modifier: Modifier) {
    GlassCard(modifier, padding = PaddingValues(16.dp)) {
        Text(title, color = TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            WeatherIcon(icon, Modifier.size(44.dp))
            Text(temp, color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(start = 8.dp))
        }
        Text(cond, color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
        if (prob >= 0) Text("Precipitation $prob%", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        Text("Wind ${f.wind(wind)}", color = TextDim, fontSize = 12.sp)
    }
}

/** A chart of one metric across the day, with a picker for which one and a touch readout. */
@Composable
private fun MetricChart(b: WeatherBundle, hours: List<HourlyPoint>, f: Fmt, is24h: Boolean) {
    var metric by remember { mutableStateOf(Metric.TEMP) }
    var touch by remember { mutableStateOf<Int?>(null) }
    val m = rememberTextMeasurer()
    val available = Metric.values().filter { mt ->
        when (mt) {
            Metric.VISIBILITY -> hours.any { !it.visibility.isNaN() }
            Metric.PRESSURE -> hours.any { !it.pressure.isNaN() }
            Metric.PRECIP -> true
            else -> true
        }
    }
    /** The chosen metric's value for an hour, in display units. */
    fun value(h: HourlyPoint): Double = when (metric) {
        Metric.TEMP -> f.tempValue(h.temp).toDouble()
        Metric.FEELS -> f.tempValue(h.feelsLike).toDouble()
        Metric.PRECIP -> h.precip
        Metric.WIND -> h.windSpeed
        Metric.UV -> h.uv
        Metric.HUMIDITY -> h.humidity.toDouble()
        Metric.PRESSURE -> h.pressure
        Metric.VISIBILITY -> h.visibility
        Metric.CLOUDS -> h.cloudCover.toDouble()
    }
    /** The chosen metric's value for an hour, formatted with its unit. */
    fun label(h: HourlyPoint): String = when (metric) {
        Metric.TEMP -> f.temp(h.temp)
        Metric.FEELS -> f.temp(h.feelsLike)
        Metric.PRECIP -> "${f.precip(h.precip)} · ${h.precipProb.coerceAtLeast(0)}%"
        Metric.WIND -> "${f.wind(h.windSpeed)} ${Fmt.compass(h.windDir)} · gusts ${f.windValue(h.windGust)}"
        Metric.UV -> "${h.uv.roundToInt()} · ${Summary.uvLevel(h.uv)}"
        Metric.HUMIDITY -> "${h.humidity}% · dew point ${f.temp(h.dewPoint)}"
        Metric.PRESSURE -> f.pressure(h.pressure)
        Metric.VISIBILITY -> if (h.visibility.isNaN()) "--" else f.dist(h.visibility)
        Metric.CLOUDS -> "${h.cloudCover}%"
    }
    val color = when (metric) {
        Metric.TEMP, Metric.FEELS -> Color(0xFFFFC46B)
        Metric.PRECIP -> PrecipBlue
        Metric.WIND -> Color(0xFF9FE3C9)
        Metric.UV -> Color(0xFFC89BFF)
        Metric.HUMIDITY -> Color(0xFF7FD3FF)
        Metric.PRESSURE -> Color(0xFFFFFFFF)
        Metric.VISIBILITY -> Color(0xFFD7E3F0)
        Metric.CLOUDS -> Color(0xFFCAD3DE)
    }
    GlassCard {
        CardTitle("Charts")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(available.size) { i ->
                val mt = available[i]
                Text(mt.label, color = if (mt == metric) Color(0xFF1B2B44) else Color.White, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (mt == metric) Color.White else Color.White.copy(alpha = 0.14f))
                        .clickable { metric = mt; touch = null }.padding(horizontal = 14.dp, vertical = 7.dp))
            }
        }
        val sel = touch?.let { hours.getOrNull(it) }
        Text(
            if (sel != null) "${Summary.timeLabel(b, sel.time, is24h)}  ·  ${label(sel)}" else "Touch and drag the chart for details",
            color = if (sel != null) Color.White else TextFaint, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
        )
        val vals = hours.map { value(it) }.map { if (it.isNaN()) 0.0 else it }
        Canvas(
            Modifier.fillMaxWidth().height(150.dp)
                .pointerInput(hours, metric) {
                    detectDragGestures(
                        onDragStart = { touch = ((it.x / size.width) * hours.size).toInt().coerceIn(0, hours.lastIndex) },
                        onDragEnd = { },
                    ) { change, _ -> touch = ((change.position.x / size.width) * hours.size).toInt().coerceIn(0, hours.lastIndex) }
                }
                .pointerInput(hours, metric) {
                    detectTapGestures { touch = ((it.x / size.width) * hours.size).toInt().coerceIn(0, hours.lastIndex) }
                }
        ) {
            val bottomPad = 20.dp.toPx()
            val h = size.height - bottomPad
            var lo = vals.min(); var hi = vals.max()
            if (metric in setOf(Metric.PRECIP, Metric.UV, Metric.WIND, Metric.CLOUDS, Metric.HUMIDITY)) lo = 0.0
            if (metric == Metric.HUMIDITY || metric == Metric.CLOUDS) hi = 100.0
            if (hi - lo < 1e-6) hi = lo + 1
            val pad = (hi - lo) * 0.12
            val top = hi + pad; val bot = if (lo == 0.0) 0.0 else lo - pad
            val step = size.width / vals.size
            fun x(i: Int) = i * step + step / 2
            fun y(v: Double) = (h - (v - bot) / (top - bot) * h).toFloat()
            for (g in 0..3) {
                val gy = h * g / 3f
                drawLine(Color.White.copy(alpha = 0.1f), Offset(0f, gy), Offset(size.width, gy), 1f)
            }
            if (metric == Metric.PRECIP) {
                vals.forEachIndexed { i, v ->
                    val bh = (h - y(v)).coerceAtLeast(if (v > 0) 2.dp.toPx() else 0f)
                    drawRoundRect(color.copy(alpha = if (touch == i) 1f else 0.8f), Offset(x(i) - step * 0.32f, h - bh), Size(step * 0.64f, bh), CornerRadius(3.dp.toPx()))
                }
                // probability line
                val pp = Path()
                hours.forEachIndexed { i, hp -> val py = h - hp.precipProb.coerceAtLeast(0) / 100f * h; if (i == 0) pp.moveTo(x(i), py) else pp.lineTo(x(i), py) }
                drawPath(pp, Color.White.copy(alpha = 0.5f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
            } else {
                val line = Path(); val area = Path()
                vals.forEachIndexed { i, v ->
                    if (i == 0) { line.moveTo(x(i), y(v)); area.moveTo(x(i), h); area.lineTo(x(i), y(v)) }
                    else {
                        val mx = (x(i - 1) + x(i)) / 2
                        line.cubicTo(mx, y(vals[i - 1]), mx, y(v), x(i), y(v))
                        area.cubicTo(mx, y(vals[i - 1]), mx, y(v), x(i), y(v))
                    }
                }
                area.lineTo(x(vals.lastIndex), h); area.close()
                drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.02f)), 0f, h))
                drawPath(line, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
            }
            touch?.let { i ->
                drawLine(Color.White.copy(alpha = 0.6f), Offset(x(i), 0f), Offset(x(i), h), 1.dp.toPx())
                if (metric != Metric.PRECIP) drawCircle(Color.White, 4.5.dp.toPx(), Offset(x(i), y(vals[i])))
            }
            val st = TextStyle(color = TextFaint, fontSize = 11.sp)
            hours.forEachIndexed { i, hp ->
                if (i % 6 == 0) {
                    val r = m.measure(Summary.hourLabel(b, hp.time, is24h), st)
                    drawText(r, topLeft = Offset((x(i) - r.size.width / 2f).coerceAtLeast(0f), h + 4.dp.toPx()))
                }
            }
        }
    }
}

/** Sunrise, sunset, UV, precipitation total and other facts for the day. */
@Composable
private fun DayFacts(b: WeatherBundle, d: DailyPoint, f: Fmt, is24h: Boolean) {
    val facts = buildList {
        add("Sunrise" to Summary.timeLabel(b, d.sunrise, is24h))
        add("Sunset" to Summary.timeLabel(b, d.sunset, is24h))
        add("Daylight" to "${(d.daylightSec / 3600).toInt()}h ${((d.daylightSec % 3600) / 60).toInt()}m")
        if (!d.sunshineSec.isNaN()) add("Sunshine" to String.format(Locale.getDefault(), "%.1f h", d.sunshineSec / 3600))
        add("Feels like" to "${f.temp(d.feelsMax)} / ${f.temp(d.feelsMin)}")
        add("UV index" to "${d.uvMax.roundToInt()} · ${Summary.uvLevel(d.uvMax)}")
        add("Precipitation" to f.precip(d.precipSum))
        if (d.precipProbMax >= 0) add("Chance" to "${d.precipProbMax}%")
        if (d.snowSum > 0) add("Snowfall" to String.format(Locale.getDefault(), "%.1f cm", d.snowSum))
        add("Wind" to "${f.wind(d.windMax)} ${Fmt.compass(d.windDir)}")
        add("Gusts" to f.wind(d.gustMax))
    }
    GlassCard {
        CardTitle("Details")
        facts.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                row.forEach { (k, v) ->
                    Column(Modifier.weight(1f)) {
                        Text(k, color = TextDim, fontSize = 13.sp)
                        Text(v, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
