/*
 * The air quality and pollen cards.
 */
package io.github.lionblaze55.aquilo.ui.cards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AirQuality
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.AqiScale
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.Dot
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.TextFaint
import io.github.lionblaze55.aquilo.ui.tiles.scaleBar
import kotlin.math.roundToInt

/** Colours for the AQI levels, good to hazardous. */
val AqiColors = listOf(Color(0xFF4CC46A), Color(0xFFF2D03B), Color(0xFFF5973A), Color(0xFFE8453C), Color(0xFF9C4FC9), Color(0xFF8A2442))

/** Whether the forecast has an air quality index for this place. */
internal fun hasAirQuality(b: WeatherBundle): Boolean = b.air?.let { it.usAqi != null || it.euAqi != null } == true

/** The air quality card: index, level, advice and the main pollutants. */
@Composable
fun AirQualityCard(b: WeatherBundle, s: AppSettings, onClick: (() -> Unit)? = null) {
    val air = b.air ?: return
    val useUs = s.aqiScale == AqiScale.US && air.usAqi != null || air.euAqi == null
    val value = (if (useUs) air.usAqi else air.euAqi) ?: return
    val scale = if (useUs) AqiScale.US else AqiScale.EU
    val (cat, level) = Summary.aqiCategory(value, scale)
    val max = if (useUs) 300f else 120f
    val series = (if (useUs) air.hourlyUs else air.hourlyEu).filter { it.first >= Clock.nowSec() - 3600 }.take(24)
    GlassCard(onClick = onClick) {
        CardTitle("Air quality", trailing = {
            Text(scale.label, color = TextFaint, fontSize = 12.sp)
            if (onClick != null) Text("  ›", color = TextFaint, fontSize = 18.sp)
        })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$value", color = Color.White, fontSize = 34.sp)
            Column(Modifier.padding(start = 14.dp)) {
                Text(cat, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(AqiColors[level], 8)
                    Text(Summary.aqiAdvice(level), color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp), maxLines = 2)
                }
            }
        }
        Canvas(Modifier.fillMaxWidth().height(20.dp).padding(vertical = 4.dp)) { scaleBar(AqiColors, value / max) }
        Spacer(Modifier.height(10.dp))
        Pollutants(air)
        if (series.size > 6) {
            Text("Next 24 hours", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
            Canvas(Modifier.fillMaxWidth().height(44.dp)) {
                val step = size.width / series.size
                val top = series.maxOf { it.second }.coerceAtLeast(if (useUs) 100 else 40).toFloat()
                series.forEachIndexed { i, (_, v) ->
                    val h = (v / top * size.height).coerceAtLeast(3.dp.toPx())
                    val color = AqiColors[Summary.aqiCategory(v, scale).second]
                    drawRoundRect(color, Offset(i * step + step * 0.18f, size.height - h), Size(step * 0.64f, h), CornerRadius(2.dp.toPx()))
                }
            }
        }
    }
}

/** The pollutants in the air now, three in a row. */
@Composable
private fun Pollutants(air: AirQuality) {
    val known = listOf("PM2.5" to air.pm25, "PM10" to air.pm10, "O₃" to air.ozone, "NO₂" to air.no2, "SO₂" to air.so2,
        "CO" to air.co).filter { it.second != null }
    known.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            row.forEach { (name, value) ->
                Column(Modifier.weight(1f)) {
                    Text(name, color = TextDim, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${value!!.roundToInt()}", color = Color.White, fontSize = 17.sp)
                        Text(" µg/m³", color = TextFaint, fontSize = 11.sp, modifier = Modifier.padding(bottom = 2.dp))
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The pollen card: each pollen type with its level. */
@Composable
fun PollenCard(b: WeatherBundle) {
    val pollen = b.air?.pollen ?: return
    if (pollen.isEmpty()) return
    GlassCard {
        CardTitle("Pollen")
        pollen.forEach { (type, v) ->
            val (label, lvl) = Summary.pollenLevel(type, v)
            Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(type, color = Color.White, fontSize = 15.sp, modifier = Modifier.width(90.dp))
                Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    for (i in 1..3) {
                        val on = i <= lvl
                        Canvas(Modifier.weight(1f).height(6.dp)) {
                            drawRoundRect(if (on) listOf(AqiColors[0], AqiColors[1],
                                AqiColors[3])[lvl - 1] else Color.White.copy(alpha = 0.18f), cornerRadius = CornerRadius(3.dp.toPx()))
                        }
                    }
                }
                Text(label, color = TextDim, fontSize = 13.sp, modifier = Modifier.width(76.dp).padding(start = 12.dp))
            }
        }
    }
}
