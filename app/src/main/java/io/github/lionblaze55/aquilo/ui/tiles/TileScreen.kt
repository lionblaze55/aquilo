/*
 * The full page that opens from a tile: a big number, a chart of today to drag across, a summary,
 * cards of its own and an explanation. It covers today only; other days have their own page in the
 * 10-day forecast.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.SkyScreen
import io.github.lionblaze55.aquilo.ui.TextDim

/** The page for one tile. Starts at the current hour; drag the chart or slider to see another time. */
@Composable
fun TileScreen(b: WeatherBundle, settings: AppSettings, kind: TileKind, onBack: () -> Unit) {
    val is24h = DateFormat.is24HourFormat(LocalContext.current)
    val today = remember(b, kind, settings) { todayFor(kind, b, settings, is24h) }
    val page = remember(today) { today?.let { kind.info.page(it) } }
    // Where the slider sits, as a point in the chart. Null means now, until it's moved.
    var picked by remember { mutableStateOf<Int?>(null) }

    SkyScreen(kind.title, b.place.name, Conditions.sky(b.current.code), b.isNightNow, b.precipRateNow(), dim = 0.4f,
        settings.animatedBackground, onBack) {
        if (today != null && page != null) {
            val times = page.series.times
            val now = times.indexOfLast { it <= Clock.nowSec() }.coerceAtLeast(0)
            val at = (picked ?: now).coerceIn(0, times.lastIndex)
            item { Readout(page, at, if (at == now) "Now" else today.clock(times[at])) }
            if (times.size > 1) item {
                GlassCard {
                    CardTitle(if (kind == TileKind.SUN) "Sun's height through the day" else "Through the day",
                        trailing = { page.series.secondLabel?.let { DashedLegend(it) } })
                    DayChart(today, page.series, at, now) { picked = it }
                    TimeSlider(at, times.size, now) { picked = it }
                }
            }
            textCard("Today", page.summary, Color.White, 16)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { kind.info.Extras(today, page, at) }
            }
        } else {
            // The page still opens without enough data. Closing itself went wrong when it was tapped repeatedly.
            textCard("No forecast right now", "The forecast for ${b.place.name} doesn't include ${kind.inWords} at the moment. " +
                "It should come back with a later update, or try another forecast model in Settings.", Color.White, 16)
        }
        textCard("About ${kind.inWords}", kind.info.about, TextDim, 14)
    }
}

/** A card with a title and a paragraph. */
private fun LazyListScope.textCard(title: String, text: String, color: Color, size: Int) = item {
    GlassCard {
        CardTitle(title)
        Text(text, color = color, fontSize = size.sp, lineHeight = (size + 6).sp)
    }
}

/** The big number for the chosen time, its unit, a line about it and which time it is. */
@Composable
private fun Readout(page: Page, at: Int, time: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp)) {
        Text(time, color = TextDim, fontSize = 15.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(page.value(at), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light, lineHeight = 70.sp)
            page.unit(at)?.let { Text(it, color = Color.White, fontSize = 22.sp, modifier = Modifier.padding(start = 6.dp, bottom = 12.dp)) }
        }
        val sub = page.sub(at)
        if (sub.isNotEmpty()) Text(sub, color = Color.White, fontSize = 17.sp)
    }
}

/** Every piece of text on a page at every time of the day, for tests. Empty if there's no page. */
internal fun pageTexts(kind: TileKind, b: WeatherBundle, s: AppSettings): List<String> {
    val page = todayFor(kind, b, s, is24h = false)?.let { kind.info.page(it) } ?: return emptyList()
    return listOf(page.summary) + page.series.times.indices.flatMap { listOf(page.value(it), page.unit(it).orEmpty(), page.sub(it)) }
}
