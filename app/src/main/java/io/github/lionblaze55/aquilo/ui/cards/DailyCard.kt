/*
 * The 10-day forecast.
 */
package io.github.lionblaze55.aquilo.ui.cards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.GlassCard
import io.github.lionblaze55.aquilo.ui.PrecipBlue
import io.github.lionblaze55.aquilo.ui.TextFaint
import io.github.lionblaze55.aquilo.ui.WeatherIcon
import io.github.lionblaze55.aquilo.ui.dayLabel
import io.github.lionblaze55.aquilo.ui.drawDrop
import io.github.lionblaze55.aquilo.widget.icon

/** The 10-day forecast card. Tapping a day opens its details. */
@Composable
fun DailyCard(b: WeatherBundle, f: Fmt, onClick: (Int) -> Unit) {
    val days = b.forecastDays.take(10)
    GlassCard(padding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 8.dp)) {
        CardTitle("${days.size}-day forecast")
        days.forEachIndexed { i, d ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onClick(b.todayIndex + i) }.height(50.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(dayLabel(b, d.date), color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Row(Modifier.width(54.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (d.precipProbMax >= 10) {
                        Canvas(Modifier.size(12.dp)) { drawDrop(size.width / 2, size.height / 2, size.height, PrecipBlue) }
                        // White like the hourly row, so it reads on any sky; the drop carries the blue.
                        Text("${d.precipProbMax}%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 3.dp))
                    }
                }
                WeatherIcon(Conditions.icon(d.code, true), Modifier.size(32.dp))
                Spacer(Modifier.width(6.dp))
                WeatherIcon(Conditions.icon(d.nightCode, false), Modifier.size(32.dp))
                Text(f.temp(d.tMax), color = Color.White, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
                Text(f.temp(d.tMin), color = TextFaint, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
            }
        }
    }
}
