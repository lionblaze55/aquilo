/*
 * Sunrise and sunset: the sun's height through the day and the twilight times. The card on the main
 * page is ui/cards/SunCard.kt.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Astronomy
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.TextFaint
import kotlin.math.roundToInt

/** Daylight, twilight or night for a sun altitude in degrees. */
private fun sunPhase(altitude: Double) = when {
    altitude > 6 -> "Daylight"
    altitude > 0 -> "Golden hour"
    altitude > -6 -> "Civil twilight"
    altitude > -12 -> "Nautical twilight"
    altitude > -18 -> "Astronomical twilight"
    else -> "Night"
}

/** Sunrise and sunset. See [TileInfo] for what each part is. */
internal object SunTile : TileInfo {
    override val inGrid = false
    override val about = "The chart follows the sun's height above the horizon through the day. Twilight is when the sun is just below the " +
        "horizon but still lights the sky. It's light enough to be outside without lamps until civil dusk, and the sky is fully dark after last light."

    override fun hasPage(today: Today) = true

    override fun page(today: Today): Page {
        val lat = today.bundle.place.lat; val lon = today.bundle.place.lon
        val times = (0 until 144).map { today.start + it * 600L } // every 10 minutes
        val heights = times.map { Astronomy.sunAltitude(it * 1000, lat, lon) }
        val noon = Astronomy.solarNoon(today.start, lat, lon)
        return Page(
            Series(times, heights, lo = minOf(-20.0, heights.min() - 4), hi = maxOf(20.0, heights.max() + 6), zero = 0.0,
                color = { a -> if (a > 0) Color(0xFFFFD25E) else if (a > -6) Color(0xFFFF9E6B) else Color(0xFF8FA6D8) },
                axis = { "${it.roundToInt()}°" }),
            value = { "${heights[it].roundToInt()}°" },
            sub = { "${sunPhase(heights[it])} · ${Fmt.compass(Astronomy.sunAzimuth(times[it] * 1000, lat, lon).roundToInt())}" },
            summary = (today.daily.noSunTimes ?: "Sunrise ${today.clock(today.daily.sunrise)}, sunset ${today.clock(today.daily.sunset)}.") +
                " At solar noon (${today.clock(noon)}) the sun reaches ${Astronomy.sunAltitude(noon * 1000, lat, lon).roundToInt()}°. " +
                daylight(today),
        )
    }

    /** "Daylight 9h 18m, 1 min shorter than yesterday." */
    private fun daylight(today: Today): String {
        val seconds = today.daily.daylightSec
        val words = "Daylight ${(seconds / 3600).toInt()}h ${((seconds % 3600) / 60).toInt()}m"
        val yesterday = today.bundle.yesterdayDaily?.daylightSec?.takeIf { it > 0 } ?: return "$words."
        val minutes = ((seconds - yesterday) / 60).roundToInt()
        return words + when {
            minutes > 0 -> ", $minutes min longer than yesterday."
            minutes < 0 -> ", ${-minutes} min shorter than yesterday."
            else -> ", the same as yesterday."
        }
    }

    /** Dawn, sunrise, solar noon, sunset, dusk and the golden hours. */
    @Composable
    override fun Extras(today: Today, page: Page, at: Int) = GlassCard {
        CardTitle("Sun times")
        val times = remember(today) { sunTimes(today) }
        times.forEach { (name, time) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                val main = name == "Sunrise" || name == "Sunset" || name == "Solar noon"
                Text(name, color = if (main) Color.White else TextDim, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(time?.let { today.clock(it) } ?: "—", color = Color.White, fontSize = 15.sp)
            }
        }
        Text("Golden hour is when the sun is low and the light is warm and soft. A dash means the sun doesn't reach that point today.",
            color = TextFaint, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp))
    }

    /** Names and times (null when the sun doesn't get that high or low), in order. */
    private fun sunTimes(today: Today): List<Pair<String, Long?>> {
        val lat = today.bundle.place.lat; val lon = today.bundle.place.lon
        /** When the sun climbs past an altitude in degrees. */
        fun up(altitude: Double) = Astronomy.sunCrossing(today.start, lat, lon, altitude, true)
        /** When the sun sinks past an altitude in degrees. */
        fun down(altitude: Double) = Astronomy.sunCrossing(today.start, lat, lon, altitude, false)
        val hasSun = today.daily.noSunTimes == null
        return listOf(
            "First light" to up(-18.0),
            "Nautical dawn" to up(-12.0),
            "Civil dawn" to up(-6.0),
            "Sunrise" to today.daily.sunrise.takeIf { hasSun },
            "Morning golden hour ends" to up(6.0),
            "Solar noon" to Astronomy.solarNoon(today.start, lat, lon),
            "Evening golden hour" to down(6.0),
            "Sunset" to today.daily.sunset.takeIf { hasSun },
            "Civil dusk" to down(-6.0),
            "Nautical dusk" to down(-12.0),
            "Last light" to down(-18.0),
        )
    }
}
