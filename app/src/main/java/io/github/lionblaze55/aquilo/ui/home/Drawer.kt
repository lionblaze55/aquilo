/*
 * The menu that slides in from the side.
 */
package io.github.lionblaze55.aquilo.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place as PlaceIcon
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.services.text
import io.github.lionblaze55.aquilo.ui.ListGroup
import io.github.lionblaze55.aquilo.ui.LocalListColors
import io.github.lionblaze55.aquilo.ui.WeatherIcon
import io.github.lionblaze55.aquilo.widget.icon

/**
 * The side menu: places with their weather, and links to other screens. [onAction] closes the menu
 * before opening one.
 */
@Composable
internal fun Drawer(
    places: List<Place>, weather: Map<String, WeatherBundle>, settings: AppSettings, current: Int, actions: HomeActions,
    onSelect: (Int) -> Unit, onAction: (() -> Unit) -> Unit, onShare: () -> Unit, onRadar: () -> Unit,
) {
    val c = LocalListColors.current
    val f = remember(settings) { Fmt(settings) }
    ModalDrawerSheet(
        modifier = Modifier.width(318.dp),
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
        drawerContainerColor = c.background,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Aquilo", color = c.text, fontSize = 26.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                IconButton(onClick = { onAction(actions.openSettings) }) { Icon(Icons.Filled.Settings, "Settings", tint = c.text) }
            }
            Spacer(Modifier.height(14.dp))
            Text("Favourite locations", color = c.subText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 30.dp, bottom = 8.dp))
            ListGroup {
                places.forEachIndexed { i, p -> DrawerPlace(p, weather[p.id], f, i == current) { onSelect(i) } }
                if (places.isEmpty()) Text("No locations yet", color = c.subText, modifier = Modifier.padding(20.dp))
            }
            Spacer(Modifier.height(14.dp))
            ListGroup {
                DrawerRow(Icons.AutoMirrored.Filled.List, "Manage locations") { onAction(actions.openLocations) }
                DrawerRow(Icons.Filled.Add, "Add location") { onAction(actions.openSearch) }
                DrawerRow(Icons.Filled.PlaceIcon, "Radar & satellite") { onAction(onRadar) }
                DrawerRow(Icons.Filled.Share, "Share weather") { onAction(onShare) }
            }
            Spacer(Modifier.height(14.dp))
            ListGroup {
                DrawerRow(Icons.Filled.KeyboardArrowDown, "Import settings") { onAction(actions.importSettings) }
                DrawerRow(Icons.Filled.KeyboardArrowUp, "Export settings") { onAction(actions.exportSettings) }
            }
            Spacer(Modifier.height(14.dp))
            ListGroup {
                DrawerRow(Icons.Filled.Settings, "Settings") { onAction(actions.openSettings) }
                DrawerRow(Icons.Filled.Info, "About Aquilo") { onAction(actions.openAbout) }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** A place in the menu with its weather now and today's high and low. */
@Composable
private fun DrawerPlace(p: Place, b: WeatherBundle?, f: Fmt, selected: Boolean, onClick: () -> Unit) {
    val c = LocalListColors.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .background(if (selected) c.accent.copy(alpha = 0.1f) else Color.Transparent)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (b != null) WeatherIcon(Conditions.icon(b.current.code, !b.isNightNow), Modifier.size(32.dp)) else Spacer(Modifier.size(32.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, color = if (selected) c.accent else c.text, fontSize = 16.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                if (p.isCurrent) Icon(Icons.Filled.LocationOn, "Current location", tint = c.subText,
                    modifier = Modifier.padding(start = 3.dp).size(14.dp))
            }
            b?.todayDaily?.let { Text("${f.temp(it.tMax)} / ${f.temp(it.tMin)}", color = c.subText, fontSize = 13.sp) }
        }
        if (b != null) Text(f.temp(b.current.temp), color = c.text, fontSize = 20.sp)
    }
}

/** One link row in the drawer. */
@Composable
private fun DrawerRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = LocalListColors.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.subText, modifier = Modifier.size(22.dp))
        Text(label, color = c.text, fontSize = 16.sp, modifier = Modifier.padding(start = 16.dp))
    }
}
