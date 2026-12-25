/*
 * What the temperature feels like with wind and humidity.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard

/** Why an hour feels warmer or colder than it is, in a few words. */
private fun reason(h: HourlyPoint): String {
    val difference = h.feelsLike - h.temp
    return when {
        difference <= -2 && h.windSpeed > 10 -> "wind makes it feel colder"
        difference <= -2 -> "feels colder than it is"
        difference >= 2 && h.humidity > 55 -> "humidity makes it feel warmer"
        difference >= 2 -> "sunshine makes it feel warmer"
        else -> "close to the actual temperature"
    }
}

/** Feels like. See [TileInfo] for what each part is. */
internal object FeelsLikeTile : TileInfo {
    override val about = "Feels like mixes the temperature with wind and humidity. Wind carries heat away from your skin so it feels colder. " +
        "Humid air stops sweat from cooling you so it feels warmer."

    @Composable
    override fun ColumnScope.GridTile(b: WeatherBundle, f: Fmt) {
        BigValue(f.temp(b.current.feelsLike))
        Text("Actual ${f.temp(b.current.temp)}", color = Color.White, fontSize = 15.sp)
        Footnote(Summary.feelsText(b.current))
    }

    override fun page(today: Today): Page {
        val f = today.format; val hours = today.hours
        val coldest = hours.minBy { it.feelsLike - it.temp }; val warmest = hours.maxBy { it.feelsLike - it.temp }
        return Page(
            Series(today.times, hours.map { it.feelsLike }, lo = hours.minOf { minOf(it.feelsLike, it.temp) } - 2,
                hi = hours.maxOf { maxOf(it.feelsLike, it.temp) } + 2,
                second = hours.map { it.temp }, secondLabel = "Actual", color = { Color(0xFFFFC46B) }, axis = { f.temp(it) }),
            value = { f.temp(today.hour(it).feelsLike) },
            sub = { "Actual ${f.temp(today.hour(it).temp)} · ${reason(today.hour(it))}" },
            summary = "Feels like ${f.temp(hours.minOf { it.feelsLike })} to ${f.temp(hours.maxOf { it.feelsLike })}. " + when {
                coldest.feelsLike - coldest.temp <= -3 -> "Wind will make it feel colder than it is, most of all around ${today.clock(coldest.time)}."
                warmest.feelsLike - warmest.temp >= 3 -> "Humidity will make it feel warmer than it is, most of all around ${today.clock(warmest.time)}."
                else -> "Close to the actual temperature all day."
            },
        )
    }

    @Composable
    override fun Extras(today: Today, page: Page, at: Int) = GlassCard {
        CardTitle("Why it feels this way")
        val f = today.format; val h = today.hour(at)
        Text(reason(h).replaceFirstChar { it.uppercase() } + ".", color = Color.White, fontSize = 16.sp)
        Facts("Actual" to f.temp(h.temp), "Feels like" to f.temp(h.feelsLike), "Wind" to f.wind(h.windSpeed), "Humidity" to "${h.humidity}%")
    }
}
