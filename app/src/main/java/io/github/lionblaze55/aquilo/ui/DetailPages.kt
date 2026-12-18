/*
 * Full-screen detail pages for the tiles on the main page: UV index, humidity, wind, feels like,
 * pressure, visibility, precipitation, sunshine, sunrise and sunset, and air quality.
 *
 * Every page has the same frame, so they feel like one family:
 *   1. a row of days to pick from,
 *   2. a big readout for the chosen time,
 *   3. a chart of the day you can drag across, with a time slider under it,
 *   4. a short summary of the day,
 *   5. extras for that kind of weather (a scale, a compass, twilight times...),
 *   6. a plain "About" card explaining what the numbers mean.
 *
 * Each kind of page is described by a [Page], built in [buildPage]. To add a new page, add a
 * [Detail] entry, a branch in [buildPage] and, if it needs them, a branch in [Extras].
 */
package io.github.lionblaze55.aquilo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.AqiScale
import io.github.lionblaze55.aquilo.data.Astronomy
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.DailyPoint
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/** The detail pages, one per tile. [title] is shown in the top bar. */
enum class Detail(val title: String) {
    UV("UV index"), HUMIDITY("Humidity"), WIND("Wind"), FEELS("Feels like"), PRESSURE("Pressure"),
    VISIBILITY("Visibility"), PRECIP("Precipitation"), SUNSHINE("Sunshine"), SUN("Sunrise & sunset"),
    AIR("Air quality"),
}

/** Colours for UV levels, low to extreme (the same as the UV tile). */
private val UvLevelColors = listOf(Color(0xFF55C46B), Color(0xFFF2D43D), Color(0xFFF59A3B), Color(0xFFE8453C), Color(0xFFA35BD6))

/** The UV level (0 low … 4 extreme) for a UV index. */
private fun uvLevelIndex(uv: Double) = when (uv.roundToInt()) { in 0..2 -> 0; in 3..5 -> 1; in 6..7 -> 2; in 8..10 -> 3; else -> 4 }

/** One day a page can show: the daily entry, its hours and when it starts. */
private class PageDay(val date: LocalDate, val daily: DailyPoint, val hours: List<HourlyPoint>, val start: Long)

/**
 * What a chart draws.
 *
 * [values] are in whatever unit is handy (the shape is what matters, labels come from [axis]).
 * [second] is an optional dashed line (gusts, actual temperature, chance of rain) on the same
 * scale, or on its own when [secondRange] is set. [zero] draws a reference line (the horizon on
 * the sun page).
 */
private class Series(
    val times: List<Long>,
    val values: List<Double>,
    val bars: Boolean = false,
    val lo: Double? = null,
    val hi: Double? = null,
    val second: List<Double>? = null,
    val secondRange: ClosedFloatingPointRange<Double>? = null,
    val secondLabel: String? = null,
    val zero: Double? = null,
    val color: (Double) -> Color,
    val axis: (Double) -> String,
)

/**
 * Everything one page shows for one day.
 *
 * [value] and [unit] are the big readout and [sub] the line under it, all for a point in the
 * series. [summary] describes the whole day in a sentence or two.
 */
private class Page(
    val series: Series,
    val value: (Int) -> String,
    val unit: (Int) -> String?,
    val sub: (Int) -> String,
    val summary: String,
)

/**
 * A detail page for one place. Starts on today at the current hour; pick another day along the
 * top and drag the chart or the slider to see any time of that day.
 */
@Composable
fun DetailScreen(b: WeatherBundle, settings: AppSettings, kind: Detail, onBack: () -> Unit) {
    val f = remember(settings) { Fmt(settings) }
    val is24h = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val days = remember(b, kind) { pageDays(b, kind) }
    if (days.isEmpty()) { LaunchedEffect(Unit) { onBack() }; return }
    var dayIdx by remember { mutableIntStateOf(0) }
    val day = days[dayIdx.coerceIn(0, days.lastIndex)]
    val page = remember(b, kind, day, settings) { buildPage(kind, b, f, day, is24h, settings) }
    val n = page.series.times.size
    val nowSec = System.currentTimeMillis() / 1000
    val nowIdx = if (day.date == b.today) page.series.times.indexOfLast { it <= nowSec }.takeIf { it >= 0 } else null
    // Where the slider sits: "now" on today, otherwise the same time of day as before.
    var picked by remember { mutableStateOf<Float?>(null) }
    val sel = ((picked ?: ((nowIdx ?: (n / 2)) / n.coerceAtLeast(1).toFloat())) * n).toInt().coerceIn(0, (n - 1).coerceAtLeast(0))
    val navBottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }

    // The sky as it is now, frosted behind the cards like on the main page.
    val sky = Conditions.sky(b.current.code)
    var glassImg by remember { mutableStateOf<ImageBitmap?>(null) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val glass = glassImg?.takeIf { rootSize.width > 0 }?.let { Glass(it, rootSize) }
    val colors = remember(sky) { skyGradient(sky, b.isNightNow, false) }
    Box(Modifier.fillMaxSize().onSizeChanged { rootSize = it }) {
        WeatherBackground(sky, night = b.isNightNow, golden = false, animated = settings.animatedBackground, dim = { 0.4f },
            precipRate = b.precipRateNow(), onGlass = { glassImg = it })
        CompositionLocalProvider(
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
                            Text(kind.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                            Text(b.place.name, color = TextDim, fontSize = 13.sp)
                        }
                    }
                }
                if (days.size > 1) item { DayChips(b, f, kind, days, dayIdx) { dayIdx = it } }
                item { Readout(b, page, sel, nowIdx, day, is24h) }
                if (n > 1) item {
                    GlassCard {
                        CardTitle(if (kind == Detail.SUN) "Sun's height through the day" else "Through the day",
                            trailing = { page.series.secondLabel?.let { Legend(it) } })
                        ScrubChart(b, page.series, day, sel, nowIdx, is24h) { picked = it }
                        TimeSlider(sel, n, nowIdx) { picked = it }
                    }
                }
                item {
                    GlassCard {
                        CardTitle(if (day.date == b.today) "Today" else day.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()))
                        Text(page.summary, color = Color.White, fontSize = 16.sp, lineHeight = 22.sp)
                    }
                }
                item { Extras(kind, b, f, day, page, sel, is24h, settings) }
                item {
                    GlassCard {
                        CardTitle("About " + if (kind == Detail.UV) "the UV index" else kind.title.lowercase(Locale.getDefault()).replace("&", "and"))
                        Text(about(kind), color = TextDim, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
        }
    }
}

/**
 * Whether an hour has the value a page charts. The forecast leaves gaps (null in the response),
 * mostly in visibility, pressure and humidity for later days; those come through as NaN or 0 and
 * would otherwise show as fog, "NaN" or a 0% reading.
 */
private fun hasValue(kind: Detail, h: HourlyPoint): Boolean = when (kind) {
    Detail.VISIBILITY -> !h.visibility.isNaN() && h.visibility > 0
    Detail.PRESSURE -> !h.pressure.isNaN() && h.pressure > 800
    Detail.HUMIDITY -> h.humidity > 0 && !h.dewPoint.isNaN()
    else -> !h.temp.isNaN()
}

/**
 * The hour that's under way, with the conditions reported for right now in place of the hourly
 * forecast, so "Now" on a page says the same as the tile that opened it.
 */
private fun withCurrent(h: HourlyPoint, b: WeatherBundle): HourlyPoint {
    val c = b.current
    /** The reported value, or the hour's own when the report is missing. */
    fun pick(now: Double, hour: Double) = if (now.isNaN()) hour else now
    return h.copy(
        temp = pick(c.temp, h.temp), feelsLike = pick(c.feelsLike, h.feelsLike),
        humidity = if (c.humidity > 0) c.humidity else h.humidity, dewPoint = pick(c.dewPoint, h.dewPoint),
        cloudCover = c.cloudCover, visibility = pick(c.visibility, h.visibility), pressure = pick(c.pressure, h.pressure),
        windSpeed = pick(c.windSpeed, h.windSpeed), windDir = c.windDir, windGust = pick(c.windGust, h.windGust), uv = pick(c.uv, h.uv),
    )
}

/**
 * The days a page can show: from today on, keeping only hours that have this page's value, and
 * only days with at least 12 of them.
 */
private fun pageDays(b: WeatherBundle, kind: Detail): List<PageDay> {
    val airTimes = b.air?.let { (if (it.hourlyUs.isNotEmpty()) it.hourlyUs else it.hourlyEu).map { p -> p.first } }.orEmpty()
    val nowSec = System.currentTimeMillis() / 1000
    return b.daily.drop(b.todayIndex).mapNotNull { d ->
        val start = d.date.atStartOfDay(b.zone).toEpochSecond()
        val hours = b.hourly.filter { it.time >= start && it.time < start + 86400 }
            .map { if (nowSec >= it.time && nowSec < it.time + 3600) withCurrent(it, b) else it }
            .filter { hasValue(kind, it) }
        val ok = when (kind) {
            Detail.SUN -> true
            Detail.AIR -> airTimes.count { it >= start && it < start + 86400 } >= 12
            else -> hours.size >= 12
        }
        if (ok) PageDay(d.date, d, hours, start) else null
    }
}

// ------------------------------------------------------------------ Pages

/** Builds the chart, readout and summary for one kind of page on one day. */
private fun buildPage(kind: Detail, b: WeatherBundle, f: Fmt, day: PageDay, is24h: Boolean, s: AppSettings): Page {
    val h = day.hours
    val t = h.map { it.time }
    /** The hour at point [i], kept within the day. */
    fun at(i: Int) = h[i.coerceIn(0, h.lastIndex)]
    /** A clock time in the place's own time zone. */
    fun time(epoch: Long) = Summary.timeLabel(b, epoch, is24h)
    return when (kind) {
        Detail.UV -> {
            val peak = h.maxBy { it.uv }
            val high = h.filter { it.uv.roundToInt() >= 3 }
            Page(
                Series(t, h.map { it.uv }, bars = true, lo = 0.0, hi = maxOf(11.0, peak.uv + 1), color = { UvLevelColors[uvLevelIndex(it)] }, axis = { "${it.roundToInt()}" }),
                value = { at(it).uv.roundToInt().toString() }, unit = { null },
                sub = { Summary.uvLevel(at(it).uv) },
                summary = if (peak.uv < 0.5) "The UV index stays at 0 all day." else buildString {
                    append("Peaks at ${peak.uv.roundToInt()} (${Summary.uvLevel(peak.uv).lowercase()}) around ${time(peak.time)}. ")
                    append(if (high.isEmpty()) "Low all day, so no protection is needed." else "Use sun protection from ${time(high.first().time)} to ${time(high.last().time + 3600)}.")
                },
            )
        }
        Detail.HUMIDITY -> {
            val avg = h.map { it.humidity }.average().roundToInt()
            val maxDew = h.maxOf { it.dewPoint }
            Page(
                Series(t, h.map { it.humidity.toDouble() }, lo = 0.0, hi = 100.0, second = h.map { it.dewPoint }, secondRange = (h.minOf { it.dewPoint } - 3)..(maxDew + 3),
                    secondLabel = "Dew point", color = { Color(0xFF7FD3FF) }, axis = { "${it.roundToInt()}%" }),
                value = { "${at(it).humidity}" }, unit = { "%" },
                sub = { "Dew point ${f.temp(at(it).dewPoint)} · ${dewComfort(at(it).dewPoint).first}" },
                summary = "Averages $avg% today. The dew point ranges from ${f.temp(h.minOf { it.dewPoint })} to ${f.temp(maxDew)}, " +
                    "so it will feel ${dewComfort(maxDew).first.lowercase()} at its stickiest.",
            )
        }
        Detail.WIND -> {
            val top = h.maxBy { it.windSpeed }
            // A missing gust comes through as 0; a gust is never below the wind itself.
            val gusts = h.map { maxOf(it.windGust, it.windSpeed) }
            val gust = gusts.max()
            Page(
                Series(t, h.map { it.windSpeed }, lo = 0.0, hi = maxOf(20.0, gust * 1.1), second = gusts, secondLabel = "Gusts",
                    color = { Color(0xFF9FE3C9) }, axis = { f.windValue(it) }),
                value = { f.windValue(at(it).windSpeed) }, unit = { f.windUnitLabel() },
                sub = { "From ${Fmt.compass(at(it).windDir)}" + if (at(it).windGust > at(it).windSpeed + 1) " · gusts ${f.wind(at(it).windGust)}" else "" },
                summary = "Strongest around ${time(top.time)} at ${f.wind(top.windSpeed)} from the ${Fmt.compass(top.windDir)}. " +
                    (if (gust > top.windSpeed + 1) "Gusts up to ${f.wind(gust)}. " else "") + "${beaufortName(Fmt.beaufort(top.windSpeed))} at its strongest.",
            )
        }
        Detail.FEELS -> {
            val lo = h.minOf { minOf(it.feelsLike, it.temp) }; val hi = h.maxOf { maxOf(it.feelsLike, it.temp) }
            val diffs = h.map { it.feelsLike - it.temp }
            Page(
                Series(t, h.map { it.feelsLike }, lo = lo - 2, hi = hi + 2, second = h.map { it.temp }, secondLabel = "Actual",
                    color = { Color(0xFFFFC46B) }, axis = { f.temp(it) }),
                value = { f.temp(at(it).feelsLike) }, unit = { null },
                sub = { "Actual ${f.temp(at(it).temp)} · ${feelsReason(at(it))}" },
                summary = "Feels like ${f.temp(h.minOf { it.feelsLike })} to ${f.temp(h.maxOf { it.feelsLike })}. " + when {
                    diffs.min() <= -3 -> "Wind will make it feel colder than it is, most of all around ${time(h[diffs.indexOf(diffs.min())].time)}."
                    diffs.max() >= 3 -> "Humidity will make it feel warmer than it is, most of all around ${time(h[diffs.indexOf(diffs.max())].time)}."
                    else -> "Close to the actual temperature all day."
                },
            )
        }
        Detail.PRESSURE -> {
            val first = h.first().pressure; val last = h.last().pressure
            Page(
                Series(t, h.map { it.pressure }, lo = h.minOf { it.pressure } - 2, hi = h.maxOf { it.pressure } + 2, color = { Color.White }, axis = { f.pressureValue(it) }),
                value = { f.pressureValue(at(it).pressure) }, unit = { s.pressureUnit.label },
                sub = { pressureTrend(h, it).let { tr -> if (tr.isEmpty()) "" else "$tr over the last 3 hours" } },
                summary = when {
                    last - first > 3 -> "Rising through the day from ${f.pressure(first)} to ${f.pressure(last)}. Calmer weather is likely."
                    first - last > 3 -> "Falling through the day from ${f.pressure(first)} to ${f.pressure(last)}. Unsettled weather may be on the way."
                    else -> "Steady through the day at around ${f.pressure(h.map { it.pressure }.average())}."
                },
            )
        }
        Detail.VISIBILITY -> {
            val vis = h.map { if (it.visibility.isNaN()) 0.0 else it.visibility }
            val worst = h[vis.indexOf(vis.min())]
            Page(
                Series(t, vis.map { it / 1000 }, lo = 0.0, hi = maxOf(20.0, vis.max() / 1000 * 1.05), color = { Color(0xFFD7E3F0) }, axis = { f.distValue(it * 1000) }),
                value = { at(it).visibility.let { v -> if (v.isNaN()) "--" else f.distValue(v) } }, unit = { s.distUnit.label },
                sub = { Summary.visibilityText(at(it).visibility).removeSuffix(".") },
                summary = if (worst.visibility >= 10000) "Clear all day, with at least ${f.dist(worst.visibility)} of visibility."
                else "Lowest around ${time(worst.time)} at ${f.dist(worst.visibility)}. ${Summary.visibilityText(worst.visibility)}",
            )
        }
        Detail.PRECIP -> {
            val total = h.sumOf { it.precip }
            val likely = h.maxBy { it.precipProb }
            // The chance is missing (-1) for days beyond the models that give one.
            val hasChance = h.any { it.precipProb >= 0 }
            Page(
                Series(t, h.map { it.precip }, bars = true, lo = 0.0, hi = maxOf(1.0, h.maxOf { it.precip } * 1.15),
                    second = if (hasChance) h.map { it.precipProb.coerceAtLeast(0).toDouble() } else null, secondRange = 0.0..100.0,
                    secondLabel = if (hasChance) "Chance" else null,
                    color = { PrecipBlue }, axis = { f.precip(it) }),
                value = { f.precip(at(it).precip) }, unit = { null },
                sub = { (if (at(it).precipProb >= 0) "${at(it).precipProb}% chance" else "In this hour") + if (at(it).snowfall > 0) " · snow" else "" },
                summary = if (total < 0.1 && likely.precipProb < 30) "No rain or snow expected."
                else "${f.precip(total)} in total." + (if (hasChance) " Most likely around ${time(likely.time)} with a ${likely.precipProb}% chance." else "") +
                    if (day.daily.snowSum > 0) " Up to ${String.format(Locale.getDefault(), "%.1f", day.daily.snowSum)} cm of snow." else "",
            )
        }
        Detail.SUNSHINE -> {
            val d = day.daily
            val daylightHours = h.filter { it.time + 1800 in d.sunrise..d.sunset }
            val clearest = (daylightHours.ifEmpty { h }).minBy { it.cloudCover }
            Page(
                Series(t, h.map { it.cloudCover.toDouble() }, bars = true, lo = 0.0, hi = 100.0,
                    color = { c -> lerpColor(Color(0xFFFFD25E), Color(0xFF9BA7B6), (c / 100).toFloat()) }, axis = { "${it.roundToInt()}%" }),
                value = { "${at(it).cloudCover}" }, unit = { "%" },
                sub = { "Cloud cover · " + if (at(it).time + 1800 in d.sunrise..d.sunset) cloudWord(at(it).cloudCover) else "night" },
                summary = buildString {
                    if (!d.sunshineSec.isNaN()) append("${hoursText(d.sunshineSec)} of sunshine out of ${hoursText(d.daylightSec)} of daylight. ")
                    append("Clearest around ${time(clearest.time)} with ${clearest.cloudCover}% cloud.")
                },
            )
        }
        Detail.SUN -> {
            val lat = b.place.lat; val lon = b.place.lon
            val times = (0 until 144).map { day.start + it * 600L }
            val alts = times.map { Astronomy.sunAltitude(it * 1000, lat, lon) }
            val noon = Astronomy.solarNoon(day.start, lat, lon)
            val noonAlt = Astronomy.sunAltitude(noon * 1000, lat, lon)
            val prev = b.daily.getOrNull(b.daily.indexOf(day.daily) - 1)
            Page(
                Series(times, alts, lo = minOf(-20.0, alts.min() - 4), hi = maxOf(20.0, alts.max() + 6), zero = 0.0,
                    color = { a -> if (a > 0) Color(0xFFFFD25E) else if (a > -6) Color(0xFFFF9E6B) else Color(0xFF8FA6D8) }, axis = { "${it.roundToInt()}°" }),
                value = { "${alts[it.coerceIn(0, 143)].roundToInt()}°" }, unit = { null },
                sub = { i -> val a = alts[i.coerceIn(0, 143)]; "${sunPhase(a)} · ${Fmt.compass(Astronomy.sunAzimuth(times[i.coerceIn(0, 143)] * 1000, lat, lon).roundToInt())}" },
                summary = buildString {
                    append("Sunrise ${time(day.daily.sunrise)}, sunset ${time(day.daily.sunset)}. ")
                    append("At solar noon (${time(noon)}) the sun reaches ${noonAlt.roundToInt()}°. ")
                    append("Daylight ${hoursMinutes(day.daily.daylightSec)}")
                    if (prev != null && prev.daylightSec > 0) {
                        val diff = ((day.daily.daylightSec - prev.daylightSec) / 60).roundToInt()
                        append(when { diff > 0 -> ", $diff min longer than the day before."; diff < 0 -> ", ${-diff} min shorter than the day before."; else -> ", the same as the day before." })
                    } else append(".")
                },
            )
        }
        Detail.AIR -> {
            val air = b.air!!
            val useUs = s.aqiScale == AqiScale.US && air.hourlyUs.isNotEmpty() || air.hourlyEu.isEmpty()
            val scale = if (useUs) AqiScale.US else AqiScale.EU
            val pts = (if (useUs) air.hourlyUs else air.hourlyEu).filter { it.first >= day.start && it.first < day.start + 86400 }
            val best = pts.minBy { it.second }; val worst = pts.maxBy { it.second }
            Page(
                Series(pts.map { it.first }, pts.map { it.second.toDouble() }, bars = true, lo = 0.0, hi = maxOf(if (useUs) 100.0 else 40.0, worst.second * 1.15),
                    color = { v -> AqiColors[Summary.aqiCategory(v.roundToInt(), scale).second] }, axis = { "${it.roundToInt()}" }),
                value = { "${pts[it.coerceIn(0, pts.lastIndex)].second}" }, unit = { scale.label },
                sub = { Summary.aqiCategory(pts[it.coerceIn(0, pts.lastIndex)].second, scale).first },
                summary = if (best.second == worst.second) "${Summary.aqiCategory(best.second, scale).first} all day at ${best.second}."
                else "Best around ${time(best.first)} at ${best.second}, worst around ${time(worst.first)} at ${worst.second} " +
                    "(${Summary.aqiCategory(worst.second, scale).first.lowercase()}). ${Summary.aqiAdvice(Summary.aqiCategory(worst.second, scale).second)}",
            )
        }
    }
}

// ------------------------------------------------------------------ Frame pieces

/** The row of days; each chip shows that day's headline number for this page. */
@Composable
private fun DayChips(b: WeatherBundle, f: Fmt, kind: Detail, days: List<PageDay>, selected: Int, onSelect: (Int) -> Unit) {
    val state = rememberLazyListState()
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(days) { i, d ->
            val on = i == selected
            val glass = LocalGlass.current
            Box(Modifier.width(62.dp).clip(RoundedCornerShape(18.dp))) {
                if (glass != null) FrostLayer(glass, Modifier.matchParentSize())
                Column(
                    Modifier.fillMaxWidth()
                        .background(if (on) Color.White.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.1f))
                        .clickable { onSelect(i) }.padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(if (d.date == b.today) "Today" else d.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()),
                        color = Color.White, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                    Text("${d.date.dayOfMonth}", color = TextDim, fontSize = 12.sp)
                    Text(chipValue(kind, b, f, d), color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
                }
            }
        }
    }
}

/** The number on a day chip: the day's peak, total or average, whichever suits the page. */
private fun chipValue(kind: Detail, b: WeatherBundle, f: Fmt, d: PageDay): String {
    val h = d.hours
    return when (kind) {
        Detail.UV -> (h.maxOfOrNull { it.uv } ?: d.daily.uvMax).let { if (it.isNaN()) "--" else "${it.roundToInt()}" }
        Detail.HUMIDITY -> if (h.isEmpty()) "--" else "${h.map { it.humidity }.average().roundToInt()}%"
        Detail.WIND -> h.maxOfOrNull { it.windSpeed }?.let { f.windValue(it) } ?: "--"
        Detail.FEELS -> h.maxOfOrNull { it.feelsLike }?.let { f.temp(it) } ?: f.temp(d.daily.feelsMax)
        Detail.PRESSURE -> if (h.isEmpty()) "--" else f.pressureValue(h.map { it.pressure }.average())
        Detail.VISIBILITY -> h.map { it.visibility }.filter { !it.isNaN() }.minOrNull()?.let { f.distValue(it) } ?: "--"
        Detail.PRECIP -> f.precip(h.sumOf { it.precip.takeUnless { p -> p.isNaN() } ?: 0.0 })
        Detail.SUNSHINE -> if (d.daily.sunshineSec.isNaN()) (if (h.isEmpty()) "--" else "${h.map { it.cloudCover }.average().roundToInt()}%") else "${(d.daily.sunshineSec / 3600).roundToInt()}h"
        Detail.SUN -> hoursMinutes(d.daily.daylightSec)
        Detail.AIR -> b.air?.let { a -> (if (a.hourlyUs.isNotEmpty()) a.hourlyUs else a.hourlyEu).filter { it.first >= d.start && it.first < d.start + 86400 }.maxOfOrNull { it.second }?.toString() } ?: "--"
    }
}

/** The big number for the chosen time, its unit, a line about it and which time it is. */
@Composable
private fun Readout(b: WeatherBundle, page: Page, sel: Int, nowIdx: Int?, day: PageDay, is24h: Boolean) {
    val t = page.series.times.getOrNull(sel) ?: return
    val whenLabel = if (sel == nowIdx) "Now" else buildString {
        append(Summary.timeLabel(b, t, is24h))
        if (day.date != b.today) append(", ").append(day.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()))
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp)) {
        Text(whenLabel, color = TextDim, fontSize = 15.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(page.value(sel), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light, lineHeight = 70.sp)
            page.unit(sel)?.let { Text(it, color = Color.White, fontSize = 22.sp, modifier = Modifier.padding(start = 6.dp, bottom = 12.dp)) }
        }
        val sub = page.sub(sel)
        if (sub.isNotEmpty()) Text(sub, color = Color.White, fontSize = 17.sp)
    }
}

/** A small dashed-line key for the chart's second line. */
@Composable
private fun Legend(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(16.dp).height(8.dp)) {
            drawLine(Color.White.copy(alpha = 0.7f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
        }
        Text(label, color = TextFaint, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

/** Which point a horizontal position on a chart or slider of [n] points is over. */
private fun indexAt(x: Float, width: Int, n: Int) = ((x / width.coerceAtLeast(1)) * n).toInt().coerceIn(0, n - 1)

/**
 * The day's chart. Night is shaded, time already gone today is dimmed, and the chosen point is
 * marked. Drag sideways or tap to pick a time; vertical drags still scroll the page, so the chart
 * never snags a scroll.
 */
@Composable
private fun ScrubChart(b: WeatherBundle, s: Series, day: PageDay, sel: Int, nowIdx: Int?, is24h: Boolean, onPick: (Float) -> Unit) {
    val m = rememberTextMeasurer()
    val n = s.times.size
    /** Selects the point under position [x] on a chart [w] pixels wide. */
    fun pick(x: Float, w: Int) = onPick((indexAt(x, w, n) + 0.5f) / n)
    Canvas(
        Modifier.fillMaxWidth().height(180.dp)
            .pointerInput(s) { detectTapGestures { pick(it.x, size.width) } }
            .pointerInput(s) { detectHorizontalDragGestures { change, _ -> change.consume(); pick(change.position.x, size.width) } }
    ) {
        val labelPad = 20.dp.toPx()
        val ch = size.height - labelPad
        val step = size.width / n
        /** The horizontal centre of point [i]. */
        fun x(i: Int) = i * step + step / 2
        val lo = s.lo ?: s.values.min(); val hi = (s.hi ?: s.values.max()).let { if (it - lo < 1e-6) lo + 1 else it }
        /** The height on the chart for value [v]. */
        fun y(v: Double) = (ch - ((v - lo) / (hi - lo)).coerceIn(0.0, 1.0) * ch).toFloat()

        // Night: the hours outside sunrise to sunset are shaded.
        s.times.forEachIndexed { i, t ->
            if (t + (s.times.getOrNull(1)?.minus(s.times[0]) ?: 3600) / 2 !in day.daily.sunrise..day.daily.sunset)
                drawRect(Color.Black.copy(alpha = 0.14f), Offset(i * step, 0f), Size(step + 0.5f, ch))
        }
        for (g in 0..3) drawLine(Color.White.copy(alpha = 0.1f), Offset(0f, ch * g / 3f), Offset(size.width, ch * g / 3f), 1f)
        s.zero?.let { z -> drawLine(Color.White.copy(alpha = 0.45f), Offset(0f, y(z)), Offset(size.width, y(z)), 1.dp.toPx()) }

        if (s.bars) {
            s.values.forEachIndexed { i, v ->
                val bh = (ch - y(v)).coerceAtLeast(if (v > 0) 2.dp.toPx() else 0f)
                drawRoundRect(s.color(v).copy(alpha = if (i == sel) 1f else 0.78f), Offset(x(i) - step * 0.33f, ch - bh), Size(step * 0.66f, bh), CornerRadius(3.dp.toPx()))
            }
        } else {
            // Soft area under the line, then the line itself coloured point by point.
            val area = Path().apply {
                moveTo(x(0), ch); s.values.forEachIndexed { i, v -> lineTo(x(i), y(v)) }; lineTo(x(n - 1), ch); close()
            }
            val base = s.color(s.values.max())
            drawPath(area, Brush.verticalGradient(listOf(base.copy(alpha = 0.3f), base.copy(alpha = 0.02f)), 0f, ch))
            for (i in 1 until n) {
                drawLine(s.color((s.values[i - 1] + s.values[i]) / 2), Offset(x(i - 1), y(s.values[i - 1])), Offset(x(i), y(s.values[i])),
                    2.4.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        s.second?.let { sec ->
            val r = s.secondRange
            fun y2(v: Double) = if (r == null) y(v) else (ch - ((v - r.start) / (r.endInclusive - r.start)).coerceIn(0.0, 1.0) * ch).toFloat()
            val p = Path().apply { sec.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y2(v)) else lineTo(x(i), y2(v)) } }
            drawPath(p, Color.White.copy(alpha = 0.6f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
        }
        // Time already gone today is dimmed.
        nowIdx?.let { ni -> if (ni > 0) drawRect(Color.Black.copy(alpha = 0.18f), Offset.Zero, Size(x(ni), ch)) }

        // The chosen time.
        drawLine(Color.White.copy(alpha = 0.75f), Offset(x(sel), 0f), Offset(x(sel), ch), 1.dp.toPx())
        if (!s.bars) {
            val p = Offset(x(sel), y(s.values[sel]))
            if (s.zero != null) {
                // The sun page marks the sun itself.
                drawCircle(Color(0x55FFE08A), 13.dp.toPx(), p)
                drawCircle(s.color(s.values[sel]), 7.dp.toPx(), p)
            } else {
                drawCircle(Color.Black.copy(alpha = 0.25f), 6.5.dp.toPx(), p)
                drawCircle(Color.White, 5.dp.toPx(), p)
            }
        }

        // Axis labels: top and bottom values on the right, hours along the bottom.
        val st = TextStyle(color = TextFaint, fontSize = 11.sp)
        listOf(hi to 0f, lo to ch).forEach { (v, yy) ->
            val r = m.measure(s.axis(v), st)
            drawText(r, topLeft = Offset(size.width - r.size.width - 2.dp.toPx(), (yy - if (yy == 0f) 0f else r.size.height.toFloat()).coerceAtLeast(0f)))
        }
        s.times.forEachIndexed { i, t ->
            val z = Instant.ofEpochSecond(t).atZone(b.zone)
            if (z.minute == 0 && z.hour % 6 == 0) {
                val r = m.measure(Summary.hourLabel(b, t, is24h), st)
                drawText(r, topLeft = Offset((x(i) - r.size.width / 2f).coerceIn(0f, size.width - r.size.width), ch + 4.dp.toPx()))
            }
        }
    }
}

/** A slider under the chart: the same time, as a track and thumb that's easy to drag precisely. */
@Composable
private fun TimeSlider(sel: Int, n: Int, nowIdx: Int?, onPick: (Float) -> Unit) {
    Canvas(
        Modifier.fillMaxWidth().height(34.dp).padding(top = 8.dp)
            .pointerInput(n) { detectTapGestures { onPick((indexAt(it.x, size.width, n) + 0.5f) / n) } }
            .pointerInput(n) { detectHorizontalDragGestures { c, _ -> c.consume(); onPick((indexAt(c.position.x, size.width, n) + 0.5f) / n) } }
    ) {
        val cy = size.height / 2
        val th = 4.dp.toPx()
        val x = (sel + 0.5f) / n * size.width
        drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(0f, cy - th / 2), Size(size.width, th), CornerRadius(th / 2))
        drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(0f, cy - th / 2), Size(x, th), CornerRadius(th / 2))
        nowIdx?.let { ni ->
            val nx = (ni + 0.5f) / n * size.width
            drawCircle(Color.White.copy(alpha = 0.7f), 2.5.dp.toPx(), Offset(nx, cy))
        }
        drawCircle(Color.Black.copy(alpha = 0.25f), 11.dp.toPx(), Offset(x, cy + 1.dp.toPx()))
        drawCircle(Color.White, 10.dp.toPx(), Offset(x, cy))
    }
}

// ------------------------------------------------------------------ Extras

/** The cards that only some pages have: scales, a compass, a gauge, twilight times and so on. */
@Composable
private fun Extras(kind: Detail, b: WeatherBundle, f: Fmt, day: PageDay, page: Page, sel: Int, is24h: Boolean, s: AppSettings) {
    val h = day.hours
    /** The hour at point [i], kept within the day. */
    fun at(i: Int) = h[i.coerceIn(0, h.lastIndex)]
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (kind) {
            Detail.UV -> ScaleCard("UV scale", listOf(
                Triple(UvLevelColors[0], "0–2  Low", "No protection needed."),
                Triple(UvLevelColors[1], "3–5  Moderate", "Sunscreen if you're out for long."),
                Triple(UvLevelColors[2], "6–7  High", "Sunscreen, a hat and sunglasses."),
                Triple(UvLevelColors[3], "8–10  Very high", "Seek shade around midday."),
                Triple(UvLevelColors[4], "11+  Extreme", "Avoid the sun in the middle of the day."),
            ), uvLevelIndex(at(sel).uv))
            Detail.HUMIDITY -> {
                val c = dewComfortLevels(f)
                ScaleCard("How the dew point feels", c, dewComfort(at(sel).dewPoint).second)
            }
            Detail.WIND -> GlassCard {
                CardTitle("Direction and strength")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Compass(at(sel).windDir, Modifier.size(120.dp))
                    Column(Modifier.padding(start = 18.dp).weight(1f)) {
                        val bft = Fmt.beaufort(at(sel).windSpeed)
                        Text("Force $bft · ${beaufortName(bft)}", color = Color.White, fontSize = 17.sp)
                        Text(beaufortEffect(bft), color = TextDim, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp))
                        Text("Coming from the ${Fmt.compass(at(sel).windDir)} (${at(sel).windDir}°)", color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            Detail.FEELS -> GlassCard {
                CardTitle("Why it feels this way")
                val p = at(sel)
                Text(feelsReason(p).replaceFirstChar { it.uppercase() } + ".", color = Color.White, fontSize = 16.sp)
                FactsRow(listOf("Actual" to f.temp(p.temp), "Feels like" to f.temp(p.feelsLike), "Wind" to f.wind(p.windSpeed), "Humidity" to "${p.humidity}%"))
            }
            Detail.PRESSURE -> GlassCard {
                CardTitle("Gauge")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                        PressureGauge(at(sel).pressure, Modifier.size(128.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(f.pressureValue(at(sel).pressure), color = Color.White, fontSize = 22.sp)
                            Text(s.pressureUnit.label, color = TextDim, fontSize = 12.sp)
                        }
                    }
                    Text(pressureTrend(h, sel).ifEmpty { "Steady" }.let { tr ->
                        when (tr) {
                            "Rising" -> "Rising. Rising pressure usually means clearer and calmer weather."
                            "Falling" -> "Falling. Falling pressure often comes before cloud, wind or rain."
                            else -> "Steady. No big change in the weather is signalled."
                        }
                    }, color = TextDim, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(start = 18.dp).weight(1f))
                }
            }
            Detail.VISIBILITY -> ScaleCard("Visibility scale", listOf(
                Triple(Color(0xFFE9F2FB), "${f.dist(20000.0)}+  Very clear", "You can see far into the distance."),
                Triple(Color(0xFFC6D6E8), "${f.dist(10000.0)}+  Clear", "Distant hills may look a little soft."),
                Triple(Color(0xFFA2B3C6), "${f.dist(4000.0)}+  Hazy", "Far-off things fade into haze."),
                Triple(Color(0xFF7E8EA1), "${f.dist(1000.0)}+  Poor", "Take care on the road."),
                Triple(Color(0xFF5B697A), "Under ${f.dist(1000.0)}  Fog", "Drive slowly with lights on."),
            ), at(sel).visibility.let { v -> when { v.isNaN() -> -1; v >= 20000 -> 0; v >= 10000 -> 1; v >= 4000 -> 2; v >= 1000 -> 3; else -> 4 } })
            Detail.PRECIP -> {
                GlassCard {
                    CardTitle("This day")
                    FactsRow(listOf(
                        "Total" to f.precip(h.sumOf { it.precip }),
                        "Highest chance" to h.maxOf { it.precipProb }.let { if (it < 0) "—" else "$it%" },
                        "Wet hours" to "${h.count { it.precip >= 0.1 }}",
                        "Snow" to if (day.daily.snowSum > 0) String.format(Locale.getDefault(), "%.1f cm", day.daily.snowSum) else "None",
                    ))
                }
                DayTotals("Coming days", b, f) { it.precipSum }
            }
            Detail.SUNSHINE -> GlassCard {
                CardTitle("Sunshine and daylight")
                val d = day.daily
                val frac = if (!d.sunshineSec.isNaN() && d.daylightSec > 0) (d.sunshineSec / d.daylightSec).toFloat().coerceIn(0f, 1f) else null
                if (frac != null) {
                    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                        drawRoundRect(Color.White.copy(alpha = 0.16f), cornerRadius = CornerRadius(7.dp.toPx()))
                        drawRoundRect(Color(0xFFFFD25E), size = Size(size.width * frac, size.height), cornerRadius = CornerRadius(7.dp.toPx()))
                    }
                }
                FactsRow(listOf(
                    "Sunshine" to (if (d.sunshineSec.isNaN()) "--" else hoursText(d.sunshineSec)),
                    "Daylight" to hoursText(d.daylightSec),
                    "Clear hours" to "${h.count { it.cloudCover < 30 && it.time + 1800 in d.sunrise..d.sunset }}",
                    "Sunny share" to (frac?.let { "${(it * 100).roundToInt()}%" } ?: "--"),
                ))
            }
            Detail.SUN -> {
                SunTimes(b, day, is24h)
                DayTotals("Daylight", b, f, label = { hoursMinutes(it) }) { it.daylightSec }
            }
            Detail.AIR -> {
                val air = b.air
                if (air != null) {
                    val pol = listOf("PM2.5" to air.pm25, "PM10" to air.pm10, "O₃ ozone" to air.ozone, "NO₂ nitrogen dioxide" to air.no2,
                        "SO₂ sulphur dioxide" to air.so2, "CO carbon monoxide" to air.co).filter { it.second != null }
                    if (pol.isNotEmpty()) GlassCard {
                        CardTitle("Pollutants now", trailing = { Text("µg/m³", color = TextFaint, fontSize = 12.sp) })
                        pol.forEach { (name, v) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(name, color = Color.White, fontSize = 15.sp)
                                    Text(pollutantNote(name), color = TextFaint, fontSize = 12.sp)
                                }
                                Text("${v!!.roundToInt()}", color = Color.White, fontSize = 17.sp)
                            }
                        }
                    }
                    if (air.pollen.isNotEmpty()) PollenCard(b)
                    val us = s.aqiScale == AqiScale.US
                    ScaleCard(if (us) "US AQI scale" else "European AQI scale",
                        (0..5).map { lvl -> Triple(AqiColors[lvl], aqiBand(lvl, us), Summary.aqiAdvice(lvl)) },
                        page.series.values.getOrNull(sel)?.let { Summary.aqiCategory(it.roundToInt(), if (us) AqiScale.US else AqiScale.EU).second } ?: -1)
                }
            }
        }
    }
}

/** A list of levels with a colour, a name and a line of advice; the current one is lit. */
@Composable
private fun ScaleCard(title: String, rows: List<Triple<Color, String, String>>, current: Int) {
    GlassCard {
        CardTitle(title)
        rows.forEachIndexed { i, (c, name, note) ->
            val on = i == current
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (on) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(c, 10)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(name, color = Color.White, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                    Text(note, color = TextDim, fontSize = 13.sp)
                }
            }
        }
    }
}

/** Facts in a two-column grid. */
@Composable
private fun FactsRow(facts: List<Pair<String, String>>) {
    facts.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            row.forEach { (k, v) ->
                Column(Modifier.weight(1f)) {
                    Text(k, color = TextDim, fontSize = 13.sp)
                    Text(v, color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** A bar per coming day for one daily number (rain total, daylight). */
@Composable
private fun DayTotals(title: String, b: WeatherBundle, f: Fmt, label: (Double) -> String = { f.precip(it) }, value: (DailyPoint) -> Double) {
    val days = b.daily.drop(b.todayIndex).take(10)
    if (days.isEmpty()) return
    val top = days.maxOf { value(it) }.coerceAtLeast(1e-6)
    val lo = if (title == "Daylight") days.minOf { value(it) } * 0.9 else 0.0
    GlassCard {
        CardTitle(title)
        days.forEach { d ->
            val v = value(d)
            Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (d.date == b.today) "Today" else d.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()),
                    color = Color.White, fontSize = 14.sp, modifier = Modifier.width(56.dp))
                Canvas(Modifier.weight(1f).height(8.dp)) {
                    drawRoundRect(Color.White.copy(alpha = 0.12f), cornerRadius = CornerRadius(4.dp.toPx()))
                    val w = (((v - lo) / (top - lo)).coerceIn(0.0, 1.0) * size.width).toFloat()
                    if (w > 0) drawRoundRect(if (title == "Daylight") Color(0xFFFFD25E) else PrecipBlue, size = Size(w.coerceAtLeast(size.height), size.height), cornerRadius = CornerRadius(4.dp.toPx()))
                }
                Text(label(v), color = TextDim, fontSize = 13.sp, modifier = Modifier.width(76.dp).padding(start = 10.dp), maxLines = 1)
            }
        }
    }
}

/** Dawn, sunrise, solar noon, sunset, dusk and the golden hours for the day. */
@Composable
private fun SunTimes(b: WeatherBundle, day: PageDay, is24h: Boolean) {
    val lat = b.place.lat; val lon = b.place.lon
    val rows = remember(day.start, lat, lon) {
        /** When the sun climbs past altitude [a]. */
        fun up(a: Double) = Astronomy.sunCrossing(day.start, lat, lon, a, true)
        /** When the sun sinks past altitude [a]. */
        fun down(a: Double) = Astronomy.sunCrossing(day.start, lat, lon, a, false)
        listOf(
            "First light" to up(-18.0), "Nautical dawn" to up(-12.0), "Civil dawn" to up(-6.0),
            "Sunrise" to day.daily.sunrise, "Morning golden hour ends" to up(6.0),
            "Solar noon" to Astronomy.solarNoon(day.start, lat, lon),
            "Evening golden hour" to down(6.0), "Sunset" to day.daily.sunset,
            "Civil dusk" to down(-6.0), "Nautical dusk" to down(-12.0), "Last light" to down(-18.0),
        )
    }
    GlassCard {
        CardTitle("Sun times")
        rows.forEach { (name, t) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(name, color = if (name == "Sunrise" || name == "Sunset" || name == "Solar noon") Color.White else TextDim, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(t?.let { Summary.timeLabel(b, it, is24h) } ?: "—", color = Color.White, fontSize = 15.sp)
            }
        }
        Text("Golden hour is when the sun is low and the light is warm and soft. A dash means the sky doesn't get that dark tonight.",
            color = TextFaint, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

// ------------------------------------------------------------------ Words

/** How a dew point feels (name, level 0–4). Thresholds in °C. */
private fun dewComfort(dew: Double): Pair<String, Int> = when {
    dew < 10 -> "Dry" to 0
    dew < 16 -> "Comfortable" to 1
    dew < 19 -> "A bit humid" to 2
    dew < 22 -> "Humid" to 3
    else -> "Oppressive" to 4
}

/** The dew point comfort scale in the user's temperature unit. */
private fun dewComfortLevels(f: Fmt) = listOf(
    Triple(Color(0xFFB7E2FF), "Below ${f.temp(10.0)}  Dry", "Crisp air. Skin and lips may feel dry."),
    Triple(Color(0xFF7FD3FF), "${f.temp(10.0)}–${f.temp(15.0)}  Comfortable", "Pleasant for most people."),
    Triple(Color(0xFF6BC7A8), "${f.temp(16.0)}–${f.temp(18.0)}  A bit humid", "You start to notice the moisture."),
    Triple(Color(0xFFF2C84B), "${f.temp(19.0)}–${f.temp(21.0)}  Humid", "Sticky. Sweat dries slowly."),
    Triple(Color(0xFFE8763C), "${f.temp(22.0)}+  Oppressive", "Heavy and muggy. Take it easy outside."),
)

/** Why an hour feels warmer or colder than it is, in a few words. */
private fun feelsReason(h: HourlyPoint): String {
    val d = h.feelsLike - h.temp
    return when {
        d <= -2 && h.windSpeed > 10 -> "wind makes it feel colder"
        d <= -2 -> "feels colder than it is"
        d >= 2 && h.humidity > 55 -> "humidity makes it feel warmer"
        d >= 2 -> "sunshine makes it feel warmer"
        else -> "close to the actual temperature"
    }
}

/** "Rising", "Falling" or "Steady" over the 3 hours before point [i], or "" without enough data. */
private fun pressureTrend(h: List<HourlyPoint>, i: Int): String {
    val now = h.getOrNull(i) ?: return ""
    val before = h.getOrNull(i - 3) ?: return ""
    return when { now.pressure - before.pressure > 1 -> "Rising"; before.pressure - now.pressure > 1 -> "Falling"; else -> "Steady" }
}

/** Beaufort scale names, force 0 to 12. */
private fun beaufortName(f: Int) = listOf("Calm", "Light air", "Light breeze", "Gentle breeze", "Moderate breeze", "Fresh breeze",
    "Strong breeze", "Near gale", "Gale", "Strong gale", "Storm", "Violent storm", "Hurricane force")[f.coerceIn(0, 12)]

/** What each Beaufort force looks like on land. */
private fun beaufortEffect(f: Int) = listOf(
    "Smoke rises straight up.", "Smoke drifts a little.", "Leaves rustle and you feel it on your face.",
    "Leaves and small twigs keep moving.", "Dust and loose paper blow about.", "Small trees sway.",
    "Large branches move. Umbrellas are hard to use.", "Whole trees move. Walking into it is hard.",
    "Twigs break off trees.", "Slight damage to roofs and fences.", "Trees uprooted. Real damage likely.",
    "Widespread damage.", "Severe and widespread damage.",
)[f.coerceIn(0, 12)]

/** A word for how cloudy an hour is. */
private fun cloudWord(c: Int) = when { c < 15 -> "clear"; c < 40 -> "mostly sunny"; c < 70 -> "partly cloudy"; c < 90 -> "mostly cloudy"; else -> "overcast" }

/** Daylight, twilight or night for a sun altitude in degrees. */
private fun sunPhase(alt: Double) = when {
    alt > 6 -> "Daylight"
    alt > 0 -> "Golden hour"
    alt > -6 -> "Civil twilight"
    alt > -12 -> "Nautical twilight"
    alt > -18 -> "Astronomical twilight"
    else -> "Night"
}

/** A short note on where each pollutant comes from. */
private fun pollutantNote(name: String) = when {
    name.startsWith("PM2.5") -> "Fine particles from smoke, traffic and industry"
    name.startsWith("PM10") -> "Dust, pollen and coarse particles"
    name.startsWith("O₃") -> "Forms in sunlight from other pollutants"
    name.startsWith("NO₂") -> "Mostly from traffic and burning fuel"
    name.startsWith("SO₂") -> "From burning coal and oil"
    else -> "From engines and incomplete burning"
}

/** The value range of AQI level [lvl] on the US or European scale. */
private fun aqiBand(lvl: Int, us: Boolean): String {
    val names = listOf("Good", "Moderate", "Unhealthy for sensitive groups", "Unhealthy", "Very unhealthy", "Hazardous")
    val eu = listOf("Good", "Fair", "Moderate", "Poor", "Very poor", "Extremely poor")
    val usR = listOf("0–50", "51–100", "101–150", "151–200", "201–300", "301+")
    val euR = listOf("0–20", "21–40", "41–60", "61–80", "81–100", "100+")
    return if (us) "${usR[lvl]}  ${names[lvl]}" else "${euR[lvl]}  ${eu[lvl]}"
}

/** "6.5 h" for a number of seconds. */
private fun hoursText(sec: Double) = String.format(Locale.getDefault(), "%.1f h", sec / 3600)

/** "9h 41m" for a number of seconds. */
private fun hoursMinutes(sec: Double) = "${(sec / 3600).toInt()}h ${((sec % 3600) / 60).toInt()}m"

/** Mixes two colours, [t] = 0 gives [a] and 1 gives [c]. */
private fun lerpColor(a: Color, c: Color, t: Float) = Color(
    a.red + (c.red - a.red) * t, a.green + (c.green - a.green) * t, a.blue + (c.blue - a.blue) * t, 1f,
)

/** The "About" text for each page. */
private fun about(kind: Detail) = when (kind) {
    Detail.UV -> "The UV index tells you how strong the sun's ultraviolet light is. It's highest around midday and in summer. " +
        "It can still be high on a cool or cloudy day, and snow, water and sand reflect it back at you."
    Detail.HUMIDITY -> "Relative humidity is how much water the air holds compared with the most it could hold at that temperature. " +
        "The dew point is a better guide to how muggy it feels. The higher it is, the stickier the air."
    Detail.WIND -> "Wind speed is the average over a few minutes, measured 10 m above the ground. Gusts are short bursts " +
        "that can be much stronger. The direction is where the wind is coming from."
    Detail.FEELS -> "Feels like mixes the temperature with wind and humidity. Wind carries heat away from your skin so it feels colder. " +
        "Humid air stops sweat from cooling you so it feels warmer."
    Detail.PRESSURE -> "Air pressure is the weight of the air above you. Falling pressure often means cloud, wind or rain is coming. " +
        "Rising pressure usually brings calmer and clearer weather."
    Detail.VISIBILITY -> "Visibility is how far away you can clearly make out things like buildings and hills. " +
        "Fog, mist, haze, rain and snow all bring it down."
    Detail.PRECIP -> "The bars show how much rain falls each hour, with snow counted as the water it melts down to. " +
        "The dashed line is the chance that any falls at all in that hour."
    Detail.SUNSHINE -> "Sunshine is the time the sun shines straight down without thick cloud in the way. " +
        "Cloud cover is how much of the sky is hidden. Night hours are shaded on the chart."
    Detail.SUN -> "The chart follows the sun's height above the horizon through the day. Twilight is when the sun is just below the " +
        "horizon but still lights the sky. It's light enough to be outside without lamps until civil dusk, and the sky is fully dark after last light."
    Detail.AIR -> "The air quality index turns the levels of common pollutants into one number. Lower is better. " +
        "It comes from a forecast model, so a nearby fire or a busy road may not show up."
}

/**
 * Every piece of text a page would show, for every day and every point in its chart. Used by
 * tests to check that gaps in the forecast never come out as "NaN" or a negative chance.
 */
internal fun detailTexts(kind: Detail, b: WeatherBundle, s: AppSettings): List<String> {
    val f = Fmt(s)
    return pageDays(b, kind).flatMap { day ->
        val page = buildPage(kind, b, f, day, false, s)
        listOf(page.summary, chipValue(kind, b, f, day)) +
            page.series.times.indices.flatMap { i -> listOf(page.value(i), page.unit(i).orEmpty(), page.sub(i)) }
    }
}
