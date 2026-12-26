/*
 * Per-widget settings shown when a widget is added or reconfigured: location, background and
 * transparency, with a live preview.
 */
package io.github.lionblaze55.aquilo.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.AquiloApp
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.Sky
import io.github.lionblaze55.aquilo.data.allPlaces
import io.github.lionblaze55.aquilo.data.primaryPlace
import io.github.lionblaze55.aquilo.ui.AquiloTheme
import io.github.lionblaze55.aquilo.ui.GroupDivider
import io.github.lionblaze55.aquilo.ui.GroupHeader
import io.github.lionblaze55.aquilo.ui.ListGroup
import io.github.lionblaze55.aquilo.ui.ListScreen
import io.github.lionblaze55.aquilo.ui.LocalListColors
import io.github.lionblaze55.aquilo.ui.WeatherIcon
import io.github.lionblaze55.aquilo.ui.sky.palette
import io.github.lionblaze55.aquilo.ui.sky.skyGradient
import kotlinx.coroutines.launch

/** Widget settings: location, background colour and transparency, with a live preview. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        setContent { AquiloTheme { ConfigScreen(id) } }
    }

    /** The widget settings screen: a live preview, then place, background and opacity. */
    @Composable
    private fun ConfigScreen(id: Int) {
        val c = LocalListColors.current
        val start = remember { WidgetPrefs.get(this, id) }
        var placeId by remember { mutableStateOf(start.placeId) }
        var bg by remember { mutableStateOf(start.bg) }
        var opacity by remember { mutableIntStateOf(start.opacity) }
        val places = remember { allPlaces() }
        val scope = rememberCoroutineScope()

        /** Saves the settings, redraws the widget and closes. */
        fun done() {
            WidgetPrefs.set(this, id, WidgetConfig(placeId, bg, opacity))
            scope.launch {
                WidgetUpdater.updateAll(this@WidgetConfigActivity)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                finish()
            }
        }

        ListScreen("Widget settings", onBack = { finish() }, actions = {
            Text("Done", color = c.accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { done() }.padding(horizontal = 16.dp, vertical = 8.dp))
        }) {
            item { Preview(placeId, bg, opacity) }
            item { GroupHeader("Location") }
            item { PlaceChoice(places, placeId) { placeId = it } }
            item { GroupHeader("Background") }
            item { BackgroundChoice(bg, opacity, { bg = it }, { opacity = it }) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    /** The list of places. Null is the first place in the app, whichever that is. */
    @Composable
    private fun PlaceChoice(places: List<Place>, selected: String?, onSelect: (String?) -> Unit) = ListGroup {
        val c = LocalListColors.current
        val options = listOf<Pair<String?, String>>(null to "Same as the first location in the app") +
            places.map { it.id to (if (it.isCurrent) "Current location (${it.name})" else it.name) }
        options.forEachIndexed { i, (id, label) ->
            if (i > 0) GroupDivider()
            Row(Modifier.fillMaxWidth().clickable { onSelect(id) }.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = selected == id, onClick = { onSelect(id) }, colors = RadioButtonDefaults.colors(selectedColor = c.accent))
                Text(label, color = c.text, fontSize = 16.sp)
            }
        }
    }

    /** The backgrounds, and a slider for how see-through it is. */
    @Composable
    private fun BackgroundChoice(selected: WidgetBg, opacity: Int, onSelect: (WidgetBg) -> Unit, onOpacity: (Int) -> Unit) = ListGroup {
        val c = LocalListColors.current
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            WidgetBg.entries.forEach { option ->
                val on = option == selected
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onSelect(option) }.padding(4.dp)) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(swatch(option))
                            .border(if (on) 3.dp else 1.dp, if (on) c.accent else c.divider, CircleShape)
                    )
                    Text(option.label, color = if (on) c.accent else c.subText, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        if (selected != WidgetBg.NONE) {
            GroupDivider()
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row {
                    Text("Transparency", color = c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text("${100 - opacity}%", color = c.subText, fontSize = 14.sp)
                }
                val slider = remember { SliderState(trackRange = 0f..100f) }
                slider.value = (100 - opacity).toFloat()
                Slider(
                    slider, onValueChange = { onOpacity(100 - it.toInt()) },
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent),
                )
            }
        }
    }

    /** The small sample shown for each background choice. */
    private fun swatch(b: WidgetBg): Brush = when (b) {
        WidgetBg.WEATHER -> Brush.verticalGradient(skyGradient(Sky.PARTLY, false, false))
        WidgetBg.LIGHT -> Brush.verticalGradient(listOf(Color(0xFFFCFCFC), Color(0xFFF0F0F0)))
        WidgetBg.DARK -> Brush.verticalGradient(listOf(Color(0xFF2A2A2C), Color(0xFF1C1C1E)))
        WidgetBg.NONE -> Brush.linearGradient(listOf(Color(0xFFD0D0D0), Color.White, Color(0xFFD0D0D0), Color.White))
    }

    /** A preview of the widget with the chosen settings. */
    @Composable
    private fun Preview(placeId: String?, bg: WidgetBg, opacity: Int) {
        val place = placeId?.let { id -> allPlaces().firstOrNull { it.id == id } } ?: primaryPlace()
        val b = place?.let { AquiloApp.repo.cached(it) }
        val f = Fmt(AquiloApp.settings.value)
        val light = bg == WidgetBg.LIGHT && opacity >= 40
        val text = if (light) Color(0xFF111111) else Color.White
        val dim = if (light) Color(0xFF6B6B6B) else Color.White.copy(alpha = 0.78f)
        val a = opacity / 100f
        val fill: Brush? = when (bg) {
            WidgetBg.WEATHER -> Brush.linearGradient((b?.palette()?.gradient
                ?: skyGradient(Sky.PARTLY, false, false)).map { it.copy(alpha = a) })
            WidgetBg.LIGHT -> Brush.linearGradient(listOf(Color(0xFFFCFCFC).copy(alpha = a), Color(0xFFFCFCFC).copy(alpha = a)))
            WidgetBg.DARK -> Brush.linearGradient(listOf(Color(0xFF1C1C1E).copy(alpha = a), Color(0xFF1C1C1E).copy(alpha = a)))
            WidgetBg.NONE -> null
        }
        // A stand-in wallpaper so transparency is visible.
        Box(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(170.dp).clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF5B6E8C), Color(0xFFB88A7A), Color(0xFF3E5470)))),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(110.dp).clip(RoundedCornerShape(24.dp))
                    .then(if (fill != null) Modifier.background(fill) else Modifier).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(b?.place?.name ?: "Location", color = text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text(b?.let { Conditions.describe(it.current.code, !it.isNightNow) } ?: "—", color = dim, fontSize = 13.sp)
                    b?.todayDaily?.let { Text("${f.temp(it.tMax)} / ${f.temp(it.tMin)}", color = dim, fontSize = 13.sp) }
                }
                if (b != null) {
                    WeatherIcon(Conditions.icon(b.current.code, !b.isNightNow), Modifier.size(48.dp))
                    Text(f.temp(b.current.temp), color = text, fontSize = 38.sp, modifier = Modifier.padding(start = 4.dp))
                }
                Spacer(Modifier.width(2.dp))
            }
        }
    }
}
