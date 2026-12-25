/*
 * The Moon card.
 */
package io.github.lionblaze55.aquilo.ui.cards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Astronomy
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.sky.drawRealMoon
import io.github.lionblaze55.aquilo.ui.sky.moonDaylight
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The Moon card: tonight's moon, its phase, moonrise and moonset. Tapping it opens the moon view,
 * or in Moon mode scrolls back up to the moon.
 */
@Composable
fun MoonCard(b: WeatherBundle, is24h: Boolean, onClick: (() -> Unit)? = null) {
    val today = b.todayDaily ?: return
    val data = remember(b.fetchedAt, today.date) {
        val nowMs = Clock.nowMs()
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
            val daylight = remember(b.fetchedAt, Clock.nowMs() / 300_000) { moonDaylight(Clock.nowMs(), b.place.lat, b.place.lon) }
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
