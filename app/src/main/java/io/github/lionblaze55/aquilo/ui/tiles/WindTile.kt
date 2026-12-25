/*
 * Wind speed, gusts and direction.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.TextDim

/** The Beaufort scale, force 0 to 12: its name and what it looks like on land. */
private val Beaufort = listOf(
    "Calm" to "Smoke rises straight up.",
    "Light air" to "Smoke drifts a little.",
    "Light breeze" to "Leaves rustle and you feel it on your face.",
    "Gentle breeze" to "Leaves and small twigs keep moving.",
    "Moderate breeze" to "Dust and loose paper blow about.",
    "Fresh breeze" to "Small trees sway.",
    "Strong breeze" to "Large branches move. Umbrellas are hard to use.",
    "Near gale" to "Whole trees move. Walking into it is hard.",
    "Gale" to "Twigs break off trees.",
    "Strong gale" to "Slight damage to roofs and fences.",
    "Storm" to "Trees uprooted. Real damage likely.",
    "Violent storm" to "Widespread damage.",
    "Hurricane force" to "Severe and widespread damage.",
)

/** Wind. See [TileInfo] for what each part is. */
internal object WindTile : TileInfo {
    override val about = "Wind speed is the average over a few minutes, measured 10 m above the ground. Gusts are short bursts " +
        "that can be much stronger. The direction is where the wind is coming from."

    @Composable
    override fun ColumnScope.GridTile(b: WeatherBundle, f: Fmt) {
        val c = b.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(f.windValue(c.windSpeed), color = Color.White, fontSize = 32.sp, lineHeight = 36.sp)
                Text(f.windUnitLabel(), color = Color.White, fontSize = 14.sp)
            }
            Compass(c.windDir, Modifier.size(70.dp))
        }
        Footnote("From ${Fmt.compass(c.windDir)}. Gusts up to ${f.wind(c.windGust)}.")
    }

    override fun page(today: Today): Page {
        val f = today.format; val hours = today.hours
        val top = hours.maxBy { it.windSpeed }
        // A missing gust comes through as 0; a gust is never below the wind itself.
        val gusts = hours.map { maxOf(it.windGust, it.windSpeed) }
        val gust = gusts.max()
        return Page(
            Series(today.times, hours.map { it.windSpeed }, lo = 0.0, hi = maxOf(20.0, gust * 1.1), second = gusts, secondLabel = "Gusts",
                color = { Color(0xFF9FE3C9) }, axis = { f.windValue(it) }),
            value = { f.windValue(today.hour(it).windSpeed) }, unit = { f.windUnitLabel() },
            sub = {
                val h = today.hour(it)
                "From ${Fmt.compass(h.windDir)}" + if (h.windGust > h.windSpeed + 1) " · gusts ${f.wind(h.windGust)}" else ""
            },
            summary = "Strongest around ${today.clock(top.time)} at ${f.wind(top.windSpeed)} from the ${Fmt.compass(top.windDir)}. " +
                (if (gust > top.windSpeed + 1) "Gusts up to ${f.wind(gust)}. " else "") + "${Beaufort[Fmt.beaufort(top.windSpeed)].first} at its strongest.",
        )
    }

    @Composable
    override fun Extras(today: Today, page: Page, at: Int) = GlassCard {
        CardTitle("Direction and strength")
        val h = today.hour(at)
        val force = Fmt.beaufort(h.windSpeed)
        val (name, effect) = Beaufort[force]
        Row(verticalAlignment = Alignment.CenterVertically) {
            Compass(h.windDir, Modifier.size(120.dp))
            Column(Modifier.padding(start = 18.dp).weight(1f)) {
                Text("Force $force · $name", color = Color.White, fontSize = 17.sp)
                Text(effect, color = TextDim, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp))
                Text("Coming from the ${Fmt.compass(h.windDir)} (${h.windDir}°)", color = TextDim, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}
