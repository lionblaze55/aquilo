/*
 * Hours of sunshine, and cloud cover.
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.aquilo.data.DailyPoint
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import kotlin.math.roundToInt

private val Sunny = Color(0xFFFFD25E)
private val Cloudy = Color(0xFF9BA7B6)

/** A word for how cloudy an hour is. */
private fun cloudWord(percent: Int) = when {
    percent < 15 -> "clear"
    percent < 40 -> "mostly sunny"
    percent < 70 -> "partly cloudy"
    percent < 90 -> "mostly cloudy"
    else -> "overcast"
}

/** From sunny yellow at 0% cloud to grey at 100%. */
private fun cloudColor(percent: Float): Color {
    val t = percent / 100
    return Color(Sunny.red + (Cloudy.red - Sunny.red) * t, Sunny.green + (Cloudy.green - Sunny.green) * t,
        Sunny.blue + (Cloudy.blue - Sunny.blue) * t, 1f)
}

/** The part of the daylight with sunshine (0..1), or null when the forecast doesn't say. */
private val DailyPoint.sunnyShare: Float?
    get() = if (sunshineSec.isNaN() || daylightSec <= 0) null else (sunshineSec / daylightSec).toFloat().coerceIn(0f, 1f)

/** Whether the middle of an hour is between sunrise and sunset. */
private fun Today.isLight(h: HourlyPoint) = h.time + 1800 in daily.sunrise..daily.sunset

/** Sunshine, or cloud cover if the forecast has no sunshine. See [TileInfo] for what each part is. */
internal object SunshineTile : TileInfo {
    override val about = "Sunshine is the time the sun shines straight down without thick cloud in the way. " +
        "Cloud cover is how much of the sky is hidden. Night hours are shaded on the chart."

    override fun gridTitle(b: WeatherBundle) = if (b.todayDaily?.sunshineSec?.isNaN() == false) "Sunshine" else "Cloud cover"

    @Composable
    override fun ColumnScope.GridTile(b: WeatherBundle, f: Fmt) {
        val d = b.todayDaily
        val clouds = b.current.cloudCover
        if (d != null && !d.sunshineSec.isNaN()) {
            BigValue(hoursText(d.sunshineSec).removeSuffix(" h"), "h")
            Canvas(Modifier.fillMaxWidth().height(18.dp).padding(top = 6.dp)) { scaleBar(listOf(Cloudy, Sunny), d.sunnyShare ?: 0f) }
            Footnote("Of ${hoursText(d.daylightSec)} of daylight. Cloud cover now $clouds%.")
        } else {
            BigValue("$clouds", "%")
            Footnote(when { clouds < 20 -> "Clear skies."; clouds < 60 -> "Some clouds."; else -> "Mostly cloudy." })
        }
    }

    override fun page(today: Today): Page {
        val d = today.daily; val hours = today.hours
        val clearest = hours.filter { today.isLight(it) }.ifEmpty { hours }.minBy { it.cloudCover }
        return Page(
            Series(today.times, hours.map { it.cloudCover.toDouble() }, bars = true, lo = 0.0, hi = 100.0,
                color = { cloudColor(it.toFloat()) }, axis = { "${it.roundToInt()}%" }),
            value = { "${today.hour(it).cloudCover}" }, unit = { "%" },
            sub = { today.hour(it).let { h -> "Cloud cover · " + if (today.isLight(h)) cloudWord(h.cloudCover) else "night" } },
            summary = (if (d.sunshineSec.isNaN()) "" else "${hoursText(d.sunshineSec)} of sunshine out of ${hoursText(d.daylightSec)} of daylight. ") +
                "Clearest around ${today.clock(clearest.time)} with ${clearest.cloudCover}% cloud.",
        )
    }

    @Composable
    override fun Extras(today: Today, page: Page, at: Int) = GlassCard {
        CardTitle("Sunshine and daylight")
        val d = today.daily
        val share = d.sunnyShare
        if (share != null) Canvas(Modifier.fillMaxWidth().height(14.dp)) {
            val round = CornerRadius(7.dp.toPx())
            drawRoundRect(Color.White.copy(alpha = 0.16f), cornerRadius = round)
            drawRoundRect(Sunny, size = Size(size.width * share, size.height), cornerRadius = round)
        }
        Facts(
            "Sunshine" to (if (d.sunshineSec.isNaN()) "--" else hoursText(d.sunshineSec)),
            "Daylight" to hoursText(d.daylightSec),
            "Clear hours" to "${today.hours.count { it.cloudCover < 30 && today.isLight(it) }}",
            "Sunny share" to (share?.let { "${(it * 100).roundToInt()}%" } ?: "--"),
        )
    }
}
