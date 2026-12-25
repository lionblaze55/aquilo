/*
 * The credits and the time of the last update, at the bottom of the page. Open-Meteo asks for the credit.
 */
package io.github.lionblaze55.aquilo.ui.cards

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WEATHER_MODELS
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.services.WeatherAlerts
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.TextFaint
import io.github.lionblaze55.aquilo.ui.dayLabel

/** Credits and update time at the bottom of the page. */
@Composable
fun Footer(b: WeatherBundle, is24h: Boolean) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Weather data by Open-Meteo.com", color = TextDim, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/")))
            }.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        val sources = buildList {
            add(WEATHER_MODELS[b.model]?.substringBefore(" (") ?: b.model)
            if (b.alerts.isNotEmpty() || WeatherAlerts.covers(b.place)) add("alerts: NWS")
        }.joinToString(" · ")
        Text(sources, color = TextFaint, fontSize = 12.sp)
        Text("Updated ${dayLabel(b, b.localDate(b.fetchedAt / 1000))} ${Summary.timeLabel(b, b.fetchedAt / 1000, is24h)}", color = TextFaint,
            fontSize = 12.sp)
    }
}
