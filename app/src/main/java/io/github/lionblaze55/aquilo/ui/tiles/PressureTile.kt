/*
 * Air pressure and whether it's rising or falling.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.TextDim

/** "Rising", "Falling" or "Steady" between two readings in hPa, or "" if the first is missing. */
private fun trend(before: Double?, now: Double): String = when {
    before == null || before.isNaN() -> ""
    now - before > 1 -> "Rising"
    before - now > 1 -> "Falling"
    else -> "Steady"
}

/** The trend over the 3 hours before point [i] in the chart. */
private fun Today.trendAt(i: Int): String = trend(hours.getOrNull(i - 3)?.pressure, hour(i).pressure)

/** Pressure. See [TileInfo] for what each part is. */
internal object PressureTile : TileInfo {
    override val about = "Air pressure is the weight of the air above you. Falling pressure often means cloud, wind or rain is coming. " +
        "Rising pressure usually brings calmer and clearer weather."

    override fun hasValue(h: HourlyPoint) = !h.pressure.isNaN() && h.pressure > 800

    @Composable
    override fun ColumnScope.GridTile(b: WeatherBundle, f: Fmt) {
        val now = b.current.pressure
        Dial(now, f, 112.dp, Modifier.fillMaxWidth().height(112.dp))
        val trend = trend(b.hourly.lastOrNull { it.time <= Clock.nowSec() - 3 * 3600 }?.pressure, now)
        if (trend.isNotEmpty()) Text(trend, color = TextDim, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
    }

    /** The gauge with the reading in the middle. */
    @Composable
    private fun Dial(hpa: Double, f: Fmt, size: Dp, modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
        PressureGauge(hpa, Modifier.size(size))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(f.pressureValue(hpa), color = Color.White, fontSize = 22.sp)
            Text(f.s.pressureUnit.label, color = TextDim, fontSize = 12.sp)
        }
    }

    override fun page(today: Today): Page {
        val f = today.format; val hours = today.hours
        val first = hours.first().pressure; val last = hours.last().pressure
        return Page(
            Series(today.times, hours.map { it.pressure }, lo = hours.minOf { it.pressure } - 2, hi = hours.maxOf { it.pressure } + 2,
                color = { Color.White }, axis = { f.pressureValue(it) }),
            value = { f.pressureValue(today.hour(it).pressure) }, unit = { f.s.pressureUnit.label },
            sub = { today.trendAt(it).let { t -> if (t.isEmpty()) "" else "$t over the last 3 hours" } },
            summary = when {
                last - first > 3 -> "Rising through the day from ${f.pressure(first)} to ${f.pressure(last)}. Calmer weather is likely."
                first - last > 3 -> "Falling through the day from ${f.pressure(first)} to ${f.pressure(last)}. Unsettled weather may be on the way."
                else -> "Steady through the day at around ${f.pressure(hours.map { it.pressure }.average())}."
            },
        )
    }

    @Composable
    override fun Extras(today: Today, page: Page, at: Int) = GlassCard {
        CardTitle("Gauge")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dial(today.hour(at).pressure, today.format, 128.dp, Modifier.size(128.dp))
            Text(
                when (today.trendAt(at)) {
                    "Rising" -> "Rising. Rising pressure usually means clearer and calmer weather."
                    "Falling" -> "Falling. Falling pressure often comes before cloud, wind or rain."
                    else -> "Steady. No big change in the weather is signalled."
                }, color = TextDim, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(start = 18.dp).weight(1f),
            )
        }
    }
}
