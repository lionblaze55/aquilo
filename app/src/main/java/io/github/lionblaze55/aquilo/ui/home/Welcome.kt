/*
 * What shows before there is any weather: the welcome screen and the page without places.
 */
package io.github.lionblaze55.aquilo.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.IconKind
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.Sky
import io.github.lionblaze55.aquilo.ui.AccentBlue
import io.github.lionblaze55.aquilo.ui.LocalMotion
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.WeatherIcon
import io.github.lionblaze55.aquilo.ui.sky.WeatherBackground

/** First-run welcome screen. */
@Composable
fun WelcomeScreen(onContinue: () -> Unit, onSearchInstead: () -> Unit, animated: Boolean = LocalMotion.current == Motion.FULL) {
    Box(Modifier.fillMaxSize()) {
        WeatherBackground(Sky.PARTLY, night = false, golden = false, animated = animated)
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(104.dp).clip(RoundedCornerShape(30.dp)).background(Brush.verticalGradient(listOf(Color(0xFF2F7FE6),
                Color(0xFF66C3F5)))), contentAlignment = Alignment.Center) {
                WeatherIcon(IconKind.SUN_CLOUD, Modifier.size(80.dp))
            }
            Text("Aquilo", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Normal, modifier = Modifier.padding(top = 20.dp))
            Text("Forecasts, radar and alerts for the places you care about.", color = TextDim, fontSize = 16.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.weight(1f))
            WelcomePoint(Icons.Filled.LocationOn, "Your location is used to show the weather where you are. It's sent only as coordinates to the forecast service.")
            WelcomePoint(Icons.Filled.Info, "Weather data comes from open sources: Open-Meteo, the National Weather Service, RainViewer and NASA. No ads and no tracking.")
            Spacer(Modifier.height(24.dp))
            Text(
                "Continue", color = AccentBlue, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color.White).clickable(onClick = onContinue).padding(vertical = 15.dp),
            )
            Text(
                "Search for a city instead", color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(50)).clickable(onClick = onSearchInstead).padding(vertical = 12.dp),
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** One line on the welcome screen: an icon and a short sentence. */
@Composable
private fun WelcomePoint(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(text, color = TextDim, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 12.dp))
    }
}

/** Shown when there are no places yet: a short welcome and ways to add one. */
@Composable
internal fun EmptyHome(locating: Boolean, actions: HomeActions) {
    Box(Modifier.fillMaxSize()) {
        WeatherBackground(Sky.PARTLY, night = false, golden = false, animated = LocalMotion.current == Motion.FULL)
        Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            WeatherIcon(IconKind.SUN_CLOUD, Modifier.size(120.dp))
            Spacer(Modifier.height(16.dp))
            if (locating) {
                Text("Finding your location…", color = Color.White, fontSize = 20.sp)
                Spacer(Modifier.height(20.dp))
                CircularProgressIndicator(color = Color.White)
            } else {
                Text("Welcome to Aquilo", color = Color.White, fontSize = 26.sp)
                Text("Add a location to see the weather.", color = TextDim, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(28.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable(onClick = actions.openSearch).padding(horizontal = 26.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, null, tint = AccentBlue, modifier = Modifier.size(20.dp))
                    Text("Search for a city", color = AccentBlue, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        Row(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(4.dp)) {
            IconButton(onClick = actions.openSearch) { Icon(Icons.Filled.Add, "Add location", tint = Color.White) }
            IconButton(onClick = actions.openSettings) { Icon(Icons.Filled.MoreVert, "Settings", tint = Color.White) }
        }
    }
}
