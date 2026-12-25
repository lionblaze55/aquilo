/*
 * The weather warning at the top of the page.
 */
package io.github.lionblaze55.aquilo.ui.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.services.WeatherAlerts
import io.github.lionblaze55.aquilo.ui.CardShape
import io.github.lionblaze55.aquilo.ui.dayLabel

/** The orange alert banner at the top of the page when there's an active weather alert. */
@Composable
fun AlertBanner(b: WeatherBundle, is24h: Boolean, onClick: () -> Unit) {
    val a = b.alerts.first()
    val color = when (WeatherAlerts.severityRank(a.severity)) {
        4 -> Color(0xFFD93A3A)
        3 -> Color(0xFFE8663A)
        2 -> Color(0xFFE6A23C)
        else -> Color(0xFFD9B93C)
    }
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(color.copy(alpha = 0.85f)).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Warning, null, tint = Color.White, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(a.event, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val until = if (a.expires > 0) "Until ${dayLabel(b, b.localDate(a.expires))} ${Summary.timeLabel(b, a.expires, is24h)}" else a.sender
            val more = if (b.alerts.size > 1) " · ${b.alerts.size - 1} more" else ""
            Text(until + more, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White)
    }
}
