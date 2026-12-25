/*
 * Air quality: the index, the pollutants behind it and pollen. The cards on the main page are in
 * ui/cards/AirCards.kt.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AirQuality
import io.github.lionblaze55.aquilo.data.AqiScale
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.TextFaint
import io.github.lionblaze55.aquilo.ui.cards.AqiColors
import io.github.lionblaze55.aquilo.ui.cards.PollenCard
import kotlin.math.roundToInt

private val UsLevels = listOf("0–50  Good", "51–100  Moderate", "101–150  Unhealthy for sensitive groups", "151–200  Unhealthy",
    "201–300  Very unhealthy", "301+  Hazardous")
private val EuLevels = listOf("0–20  Good", "21–40  Fair", "41–60  Moderate", "61–80  Poor", "81–100  Very poor", "100+  Extremely poor")

/** Today's hourly index (time and value), on [scaleOf]'s scale. */
private fun Today.hourlyAir(): List<Pair<Long, Int>> {
    val air = bundle.air ?: return emptyList()
    return (if (scaleOf(this) == AqiScale.US) air.hourlyUs else air.hourlyEu).filter { it.first >= start && it.first < start + 86400 }
}

/** The scale to show: the one from Settings, unless only the other one has data. */
private fun scaleOf(today: Today): AqiScale {
    val air = today.bundle.air
    return when {
        air == null -> today.settings.aqiScale
        air.hourlyEu.isEmpty() -> AqiScale.US
        air.hourlyUs.isEmpty() -> AqiScale.EU
        else -> today.settings.aqiScale
    }
}

/** Air quality. See [TileInfo] for what each part is. */
internal object AirTile : TileInfo {
    override val inGrid = false
    override val about = "The air quality index turns the levels of common pollutants into one number. Lower is better. " +
        "It comes from a forecast model, so a nearby fire or a busy road may not show up."

    override fun hasPage(today: Today) = today.hourlyAir().size >= 12

    override fun page(today: Today): Page {
        val points = today.hourlyAir()
        val scale = scaleOf(today)
        /** The level's name and number (0–5) for an index. */
        fun level(index: Int) = Summary.aqiCategory(index, scale)
        val best = points.minBy { it.second }; val worst = points.maxBy { it.second }
        return Page(
            Series(points.map { it.first }, points.map { it.second.toDouble() }, bars = true, lo = 0.0,
                hi = maxOf(if (scale == AqiScale.US) 100.0 else 40.0, worst.second * 1.15),
                color = { AqiColors[level(it.roundToInt()).second] }, axis = { "${it.roundToInt()}" }),
            value = { "${points[it].second}" }, unit = { scale.label },
            sub = { level(points[it].second).first },
            summary = if (best.second == worst.second) "${level(best.second).first} all day at ${best.second}."
            else "Best around ${today.clock(best.first)} at ${best.second}, worst around ${today.clock(worst.first)} at ${worst.second} " +
                "(${level(worst.second).first.lowercase()}). ${Summary.aqiAdvice(level(worst.second).second)}",
        )
    }

    @Composable
    override fun Extras(today: Today, page: Page, at: Int) {
        val air = today.bundle.air ?: return
        Pollutants(air)
        if (air.pollen.isNotEmpty()) PollenCard(today.bundle)
        val scale = scaleOf(today)
        val names = if (scale == AqiScale.US) UsLevels else EuLevels
        ScaleCard(
            if (scale == AqiScale.US) "US AQI scale" else "European AQI scale",
            names.mapIndexed { i, name -> Level(AqiColors[i], name, Summary.aqiAdvice(i)) },
            Summary.aqiCategory(page.series.values[at].roundToInt(), scale).second,
        )
    }

    /** What's in the air right now, with where each pollutant comes from. */
    @Composable
    private fun Pollutants(air: AirQuality) {
        val known = listOf(
            Triple("PM2.5", "Fine particles from smoke, traffic and industry", air.pm25),
            Triple("PM10", "Dust, pollen and coarse particles", air.pm10),
            Triple("O₃ ozone", "Forms in sunlight from other pollutants", air.ozone),
            Triple("NO₂ nitrogen dioxide", "Mostly from traffic and burning fuel", air.no2),
            Triple("SO₂ sulphur dioxide", "From burning coal and oil", air.so2),
            Triple("CO carbon monoxide", "From engines and incomplete burning", air.co),
        ).filter { it.third != null }
        if (known.isEmpty()) return
        GlassCard {
            CardTitle("Pollutants now", trailing = { Text("µg/m³", color = TextFaint, fontSize = 12.sp) })
            known.forEach { (name, source, value) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, color = Color.White, fontSize = 15.sp)
                        Text(source, color = TextFaint, fontSize = 12.sp)
                    }
                    Text("${value!!.roundToInt()}", color = Color.White, fontSize = 17.sp)
                }
            }
        }
    }
}
