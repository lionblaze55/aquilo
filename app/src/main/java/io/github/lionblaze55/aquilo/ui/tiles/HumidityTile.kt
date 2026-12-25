/*
 * Humidity and dew point.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.PrecipBlue
import kotlin.math.roundToInt

/** How a dew point in °C feels: a name and its level (0–4). */
private fun dewComfort(dew: Double): Pair<String, Int> = when {
    dew < 10 -> "Dry" to 0
    dew < 16 -> "Comfortable" to 1
    dew < 19 -> "A bit humid" to 2
    dew < 22 -> "Humid" to 3
    else -> "Oppressive" to 4
}

/** Humidity. See [TileInfo] for what each part is. */
internal object HumidityTile : TileInfo {
    override val about = "Relative humidity is how much water the air holds compared with the most it could hold at that temperature. " +
        "The dew point is a better guide to how muggy it feels. The higher it is, the stickier the air."

    override fun hasValue(h: HourlyPoint) = h.humidity > 0 && !h.dewPoint.isNaN()

    @Composable
    override fun ColumnScope.GridTile(b: WeatherBundle, f: Fmt) {
        val humidity = b.current.humidity
        BigValue("$humidity", "%")
        // Ten blocks, one for every 10%.
        Canvas(Modifier.fillMaxWidth().height(18.dp).padding(top = 6.dp)) {
            val gap = 3.dp.toPx(); val w = (size.width - gap * 9) / 10
            for (i in 0 until 10) {
                val on = (i + 1) * 10 <= humidity + 5
                drawRoundRect(if (on) PrecipBlue else Color.White.copy(alpha = 0.18f), Offset(i * (w + gap), 0f), Size(w, size.height),
                    CornerRadius(3.dp.toPx()))
            }
        }
        Footnote(Summary.humidityText(b.current, f))
    }

    override fun page(today: Today): Page {
        val f = today.format; val hours = today.hours
        val average = hours.map { it.humidity }.average().roundToInt()
        val lowest = hours.minOf { it.dewPoint }; val highest = hours.maxOf { it.dewPoint }
        return Page(
            Series(today.times, hours.map { it.humidity.toDouble() }, lo = 0.0, hi = 100.0,
                second = hours.map { it.dewPoint }, secondRange = (lowest - 3)..(highest + 3), secondLabel = "Dew point",
                color = { Color(0xFF7FD3FF) }, axis = { "${it.roundToInt()}%" }),
            value = { "${today.hour(it).humidity}" }, unit = { "%" },
            sub = { today.hour(it).dewPoint.let { dew -> "Dew point ${f.temp(dew)} · ${dewComfort(dew).first}" } },
            summary = "Averages $average% today. The dew point ranges from ${f.temp(lowest)} to ${f.temp(highest)}, " +
                "so it will feel ${dewComfort(highest).first.lowercase()} at its stickiest.",
        )
    }

    @Composable
    override fun Extras(today: Today, page: Page, at: Int) {
        val f = today.format
        ScaleCard("How the dew point feels", listOf(
            Level(Color(0xFFB7E2FF), "Below ${f.temp(10.0)}  Dry", "Crisp air. Skin and lips may feel dry."),
            Level(Color(0xFF7FD3FF), "${f.temp(10.0)}–${f.temp(15.0)}  Comfortable", "Pleasant for most people."),
            Level(Color(0xFF6BC7A8), "${f.temp(16.0)}–${f.temp(18.0)}  A bit humid", "You start to notice the moisture."),
            Level(Color(0xFFF2C84B), "${f.temp(19.0)}–${f.temp(21.0)}  Humid", "Sticky. Sweat dries slowly."),
            Level(Color(0xFFE8763C), "${f.temp(22.0)}+  Oppressive", "Heavy and muggy. Take it easy outside."),
        ), dewComfort(today.hour(at).dewPoint).second)
    }
}
