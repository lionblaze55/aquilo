/*
 * Rain and snow.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.PrecipBlue

/** Precipitation. See [TileInfo] for what each part is. */
internal object PrecipitationTile : TileInfo {
    override val about = "The bars show how much rain falls each hour, with snow counted as the water it melts down to. " +
        "The dashed line is the chance that any falls at all in that hour."

    @Composable
    override fun ColumnScope.GridTile(b: WeatherBundle, f: Fmt) {
        val now = Clock.nowSec()
        val past = b.hourly.filter { it.time in (now - 86400)..now }.sumOf { it.precip }
        val next = b.hourly.filter { it.time in now..(now + 86400) }.sumOf { it.precip }
        BigValue(f.precip(past))
        Text("in last 24 h", color = Color.White, fontSize = 15.sp)
        Footnote(if (next >= 0.1) "${f.precip(next)} expected in the next 24 h." else "None expected in the next 24 h.")
    }

    override fun page(today: Today): Page {
        val f = today.format; val hours = today.hours
        val total = hours.sumOf { it.precip }
        val likely = hours.maxBy { it.precipProb }
        // Some forecast models don't give a chance; it's -1 then.
        val hasChance = hours.any { it.precipProb >= 0 }
        val snow = today.daily.snowSum
        return Page(
            Series(today.times, hours.map { it.precip }, bars = true, lo = 0.0, hi = maxOf(1.0, hours.maxOf { it.precip } * 1.15),
                second = if (hasChance) hours.map { it.precipProb.coerceAtLeast(0).toDouble() } else null, secondRange = 0.0..100.0,
                secondLabel = if (hasChance) "Chance" else null, color = { PrecipBlue }, axis = { f.precip(it) }),
            value = { f.precip(today.hour(it).precip) },
            sub = {
                val h = today.hour(it)
                (if (h.precipProb >= 0) "${h.precipProb}% chance" else "In this hour") + if (h.snowfall > 0) " · snow" else ""
            },
            summary = if (total < 0.1 && likely.precipProb < 30) "No rain or snow expected."
            else "${f.precip(total)} in total." +
                (if (hasChance) " Most likely around ${today.clock(likely.time)} with a ${likely.precipProb}% chance." else "") +
                if (snow > 0) " Up to ${f.snow(snow)} of snow." else "",
        )
    }

    @Composable
    override fun Extras(today: Today, page: Page, at: Int) = GlassCard {
        CardTitle("Today's totals")
        val f = today.format; val hours = today.hours; val snow = today.daily.snowSum
        Facts(
            "Total" to f.precip(hours.sumOf { it.precip }),
            "Highest chance" to hours.maxOf { it.precipProb }.let { if (it < 0) "—" else "$it%" },
            "Wet hours" to "${hours.count { it.precip >= 0.1 }}",
            "Snow" to if (snow > 0) f.snow(snow) else "None",
        )
    }
}
