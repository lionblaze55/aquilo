/*
 * One day, opened from the 10-day forecast.
 */
package io.github.lionblaze55.aquilo.ui.day

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.DailyPoint
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.IconKind
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.FrostLayer
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.LocalGlass
import io.github.lionblaze55.aquilo.ui.SkyScreen
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.TextFaint
import io.github.lionblaze55.aquilo.ui.WeatherIcon
import io.github.lionblaze55.aquilo.ui.cards.HourlyStrip
import io.github.lionblaze55.aquilo.widget.icon
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The details for one day: a day picker, a summary, day and night, hourly, a chart and facts.
 * [startIndex] is the day to open, as a position in the bundle's list of days.
 */
@Composable
fun DayScreen(b: WeatherBundle, settings: AppSettings, startIndex: Int, onBack: () -> Unit) {
    if (b.daily.isEmpty()) { LaunchedEffect(Unit) { onBack() }; return }
    val f = remember(settings) { Fmt(settings) }
    val is24h = DateFormat.is24HourFormat(LocalContext.current)
    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, b.daily.lastIndex)) }
    val d = b.daily[index]
    val hours = remember(index, b) {
        val start = d.date.atStartOfDay(b.zone).toEpochSecond()
        b.hourly.filter { it.time >= start && it.time < start + 86400 }
    }
    // A typical rate for that day: its total spread over the hours it actually rains or snows.
    val wetHours = hours.count { it.precip > 0.05 }
    val rate = if (wetHours == 0) 0.0 else d.precipSum / wetHours

    SkyScreen(b.place.name, "Daily details", Conditions.sky(d.allDayCode), night = false, rate, dim = 0.35f, settings.animatedBackground, onBack) {
        item { DaySelector(b, f, index) { index = it } }
        item { DayHeader(d, f) }
        item { DayNightSplit(b, d, hours, f) }
        if (hours.isNotEmpty()) item {
            GlassCard(padding = PaddingValues(top = 16.dp, bottom = 8.dp)) {
                CardTitle("Hourly", Modifier.padding(horizontal = 18.dp))
                HourlyStrip(b, f, is24h, hours, showNow = false)
            }
        }
        if (hours.size > 3) item { MetricChart(b, hours, f, is24h) }
        item { DayFacts(b, d, f, is24h) }
    }
}

/** The row of day buttons at the top; the selected day is lit. */
@Composable
private fun DaySelector(b: WeatherBundle, f: Fmt, selected: Int, onSelect: (Int) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(Unit) { state.scrollToItem((selected - 1).coerceAtLeast(0)) }
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(b.daily) { i, d ->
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
                    WeatherIcon(Conditions.icon(d.allDayCode, true), Modifier.size(30.dp).padding(vertical = 2.dp))
                    Text(f.temp(d.tMax), color = Color.White, fontSize = 13.sp)
                    Text(f.temp(d.tMin), color = TextFaint, fontSize = 12.sp)
                }
            }
        }
    }
}

/** The selected day's date, conditions, high and low. */
@Composable
private fun DayHeader(d: DailyPoint, f: Fmt) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(d.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Locale.getDefault())), color = TextDim,
                fontSize = 14.sp)
            Text(Conditions.describe(d.allDayCode), color = Color.White, fontSize = 26.sp, modifier = Modifier.padding(top = 4.dp))
            Text("${f.temp(d.tMax)} / ${f.temp(d.tMin)}", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(top = 2.dp))
        }
        WeatherIcon(Conditions.icon(d.allDayCode, true), Modifier.size(92.dp))
    }
}

/** Day and night side by side. The night goes on until the next morning, like its icon. */
@Composable
private fun DayNightSplit(b: WeatherBundle, d: DailyPoint, hours: List<HourlyPoint>, f: Fmt) {
    val dayH = hours.filter { it.time in d.sunrise..d.sunset }
    val nightH = remember(b, d) { b.nightHours(d) }
    // Both as tall as the taller one, since a long name takes two lines.
    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HalfCard("Day", Conditions.icon(d.code, true), Conditions.describe(d.code), "High ${f.temp(d.tMax)}",
            dayH.maxOfOrNull { it.precipProb } ?: d.precipProbMax, dayH.maxOfOrNull { it.windSpeed } ?: d.windMax, f)
        HalfCard("Night", Conditions.icon(d.nightCode, false), Conditions.describe(d.nightCode, false),
            "Low ${f.temp(nightH.minOfOrNull { it.temp } ?: d.tMin)}",
            nightH.maxOfOrNull { it.precipProb } ?: d.precipProbMax, nightH.maxOfOrNull { it.windSpeed } ?: d.windMax, f)
    }
}

/** Half of the day/night split: icon, temperature, conditions, precipitation chance and wind. */
@Composable
private fun RowScope.HalfCard(title: String, icon: IconKind, cond: String, temp: String, prob: Int, wind: Double, f: Fmt) {
    GlassCard(Modifier.weight(1f).fillMaxHeight(), padding = PaddingValues(16.dp)) {
        Text(title, color = TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            WeatherIcon(icon, Modifier.size(44.dp))
            Text(temp, color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(start = 8.dp))
        }
        Text(cond, color = Color.White, fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        // Pushes the rest down, so it lines up in both cards.
        Spacer(Modifier.weight(1f))
        if (prob >= 0) Text("Precipitation $prob%", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        Text("Wind ${f.wind(wind)}", color = TextDim, fontSize = 12.sp)
    }
}

/** Sunrise, sunset, UV, precipitation total and other facts for the day. */
@Composable
private fun DayFacts(b: WeatherBundle, d: DailyPoint, f: Fmt, is24h: Boolean) {
    val facts = buildList {
        add("Sunrise" to if (d.noSunTimes == null) Summary.timeLabel(b, d.sunrise, is24h) else "—")
        add("Sunset" to if (d.noSunTimes == null) Summary.timeLabel(b, d.sunset, is24h) else "—")
        add("Daylight" to "${(d.daylightSec / 3600).toInt()}h ${((d.daylightSec % 3600) / 60).toInt()}m")
        if (!d.sunshineSec.isNaN()) add("Sunshine" to String.format(Locale.getDefault(), "%.1f h", d.sunshineSec / 3600))
        add("Feels like" to "${f.temp(d.feelsMax)} / ${f.temp(d.feelsMin)}")
        add("UV index" to "${d.uvMax.roundToInt()} · ${Summary.uvLevel(d.uvMax)}")
        add("Precipitation" to f.precip(d.precipSum))
        if (d.precipProbMax >= 0) add("Chance" to "${d.precipProbMax}%")
        if (d.snowSum > 0) add("Snowfall" to f.snow(d.snowSum))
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
