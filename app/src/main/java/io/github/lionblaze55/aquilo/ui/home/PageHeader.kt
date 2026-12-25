/*
 * The top of a page: the place, the temperature and the conditions.
 */
package io.github.lionblaze55.aquilo.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.HeaderShadow
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The top of a page: place name, big temperature, conditions, high and low, and feels-like.
 * [compact] is the smaller one under the moon in Moon mode, and [error] replaces the time.
 */
@Composable
internal fun PageHeader(b: WeatherBundle, f: Fmt, is24h: Boolean, error: String?, compact: Boolean, modifier: Modifier) {
    val height = (LocalConfiguration.current.screenHeightDp * if (compact) 0.34f else 0.41f).dp
    val c = b.current
    val today = b.todayDaily
    val shadow = TextStyle(shadow = HeaderShadow)
    Column(
        modifier.fillMaxWidth().height(height)
            .then(if (compact) Modifier.padding(top = 4.dp, bottom = 12.dp) else Modifier.statusBarsPadding().padding(top = 18.dp, bottom = 14.dp))
            .padding(start = 10.dp, end = 10.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (b.place.isCurrent) Icon(Icons.Filled.LocationOn, "Current location", tint = Color.White,
                modifier = Modifier.size(18.dp).padding(end = 2.dp))
            Text(b.place.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 300.dp), style = shadow)
        }
        Spacer(Modifier.weight(0.35f))
        // Capped so huge accessibility font sizes don't push the temperature off-screen.
        val bigTemp = (if (compact) 64f else 88f).let { (it / LocalDensity.current.fontScale * LocalDensity.current.fontScale.coerceAtMost(1.15f)).sp }
        Text(f.temp(c.temp), color = Color.White, fontSize = bigTemp, fontWeight = FontWeight.Light, lineHeight = bigTemp, style = shadow,
            maxLines = 1)
        Text(Conditions.describe(c.code, !b.isNightNow), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, style = shadow,
            modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(10.dp))
        if (today != null) Text("\u2191${f.temp(today.tMax)} / \u2193${f.temp(today.tMin)}", color = Color.White, fontSize = 15.sp, style = shadow)
        Text("Feels like ${f.temp(c.feelsLike)}", color = Color.White, fontSize = 15.sp, style = shadow, modifier = Modifier.padding(top = 2.dp))
        val now = remember(b.fetchedAt, Clock.nowMs() / 60_000) {
            Clock.instant().atZone(b.zone).format(DateTimeFormatter.ofPattern(if (is24h) "EEE, HH:mm" else "EEE, h:mm a", Locale.getDefault()))
        }
        Text(error ?: now, color = if (error != null) Color(0xFFFFD1D1) else Color.White, fontSize = 15.sp, style = shadow,
            modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.weight(1f))
    }
}
