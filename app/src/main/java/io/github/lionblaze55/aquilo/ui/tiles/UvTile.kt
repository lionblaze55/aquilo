/*
 * UV index: how strong the sun is.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import kotlin.math.roundToInt

/** Colours for UV levels, low to extreme. */
private val UvColors = listOf(Color(0xFF55C46B), Color(0xFFF2D43D), Color(0xFFF59A3B), Color(0xFFE8453C), Color(0xFFA35BD6))

/** The UV level (0 low … 4 extreme) for a UV index. */
private fun uvLevel(uv: Double) = when (uv.roundToInt()) { in 0..2 -> 0; in 3..5 -> 1; in 6..7 -> 2; in 8..10 -> 3; else -> 4 }

/** UV index. See [TileInfo] for what each part is. */
internal object UvTile : TileInfo {
    override val about = "The UV index tells you how strong the sun's ultraviolet light is. It's highest around midday and in summer. " +
        "It can still be high on a cool or cloudy day, and snow, water and sand reflect it back at you."

    @Composable
    override fun ColumnScope.GridTile(b: WeatherBundle, f: Fmt) {
        val uv = b.current.uv
        BigValue(uv.roundToInt().toString())
        Text(Summary.uvLevel(uv), color = Color.White, fontSize = 16.sp)
        Canvas(Modifier.fillMaxWidth().height(18.dp).padding(top = 4.dp)) { scaleBar(UvColors, (uv / 11).toFloat()) }
        // Only a peak that is still to come is mentioned.
        val ahead = b.todayAhead()?.uvMax ?: uv
        Footnote(Summary.uvAdvice(ahead).let { if (ahead > uv + 1) "Peaks at ${ahead.roundToInt()} later today. $it" else it })
    }

    override fun page(today: Today): Page {
        val hours = today.hours
        val peak = hours.maxBy { it.uv }
        val high = hours.filter { it.uv.roundToInt() >= 3 }
        return Page(
            Series(today.times, hours.map { it.uv }, bars = true, lo = 0.0, hi = maxOf(11.0, peak.uv + 1),
                color = { UvColors[uvLevel(it)] }, axis = { "${it.roundToInt()}" }),
            value = { today.hour(it).uv.roundToInt().toString() },
            sub = { Summary.uvLevel(today.hour(it).uv) },
            summary = if (peak.uv < 0.5) "The UV index stays at 0 all day." else buildString {
                append("Peaks at ${peak.uv.roundToInt()} (${Summary.uvLevel(peak.uv).lowercase()}) around ${today.clock(peak.time)}. ")
                append(
                    if (high.isEmpty()) "Low all day, so no protection is needed."
                    else "Use sun protection from ${today.clock(high.first().time)} to ${today.clock(high.last().time + 3600)}."
                )
            },
        )
    }

    @Composable
    override fun Extras(today: Today, page: Page, at: Int) = ScaleCard("UV scale", listOf(
        Level(UvColors[0], "0–2  Low", "No protection needed."),
        Level(UvColors[1], "3–5  Moderate", "Sunscreen if you're out for long."),
        Level(UvColors[2], "6–7  High", "Sunscreen, a hat and sunglasses."),
        Level(UvColors[3], "8–10  Very high", "Seek shade around midday."),
        Level(UvColors[4], "11+  Extreme", "Avoid the sun in the middle of the day."),
    ), uvLevel(today.hour(at).uv))
}
