/*
 * Full list of active weather alerts for a place.
 */
package io.github.lionblaze55.aquilo.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.services.WeatherAlerts
import io.github.lionblaze55.aquilo.data.services.text

/** The full text of each active weather alert for a place. */
@Composable
fun AlertsScreen(b: WeatherBundle, onBack: () -> Unit) {
    val c = LocalListColors.current
    val is24h = DateFormat.is24HourFormat(LocalContext.current)
    ListScreen("Weather alerts", onBack, subtitle = b.place.name) {
        b.alerts.forEach { a ->
            item {
                ListGroup(Modifier.padding(bottom = 12.dp)) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(a.event, color = c.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (a.severity.isNotBlank()) Text(a.severity, color = Color.White, fontSize = 12.sp,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(
                                    when (WeatherAlerts.severityRank(a.severity)) { 4 -> Color(0xFFD93A3A); 3 -> Color(0xFFE8663A); 2 -> Color(0xFFE6A23C); else -> Color(0xFF8E9AAB) }
                                ).padding(horizontal = 10.dp, vertical = 3.dp))
                        }
                        val from = if (a.effective > 0) "${dayLabel(b, b.localDate(a.effective))} ${io.github.lionblaze55.aquilo.data.Summary.timeLabel(b, a.effective, is24h)}" else ""
                        val to = if (a.expires > 0) "${dayLabel(b, b.localDate(a.expires))} ${io.github.lionblaze55.aquilo.data.Summary.timeLabel(b, a.expires, is24h)}" else ""
                        Text(listOf(from, to).filter { it.isNotBlank() }.joinToString(" – "), color = c.subText, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                        if (a.headline.isNotBlank()) Text(a.headline, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 10.dp))
                        Text(a.description, color = c.text, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp))
                        if (a.instruction.isNotBlank()) {
                            Text("What to do", color = c.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                            Text(a.instruction, color = c.text, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                        Text("Issued by ${a.sender}", color = c.subText, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        }
    }
}
