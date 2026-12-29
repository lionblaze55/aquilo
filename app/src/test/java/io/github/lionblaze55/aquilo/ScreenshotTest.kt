/*
 * Pictures of every screen, compared with saved ones so nothing changes by accident.
 */
package io.github.lionblaze55.aquilo

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.lionblaze55.aquilo.data.*
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.AppUpdater
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.IconKind
import io.github.lionblaze55.aquilo.data.Sky
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.*
import io.github.lionblaze55.aquilo.ui.AlertsScreen
import io.github.lionblaze55.aquilo.ui.AquiloTheme
import io.github.lionblaze55.aquilo.ui.Glass
import io.github.lionblaze55.aquilo.ui.ListScreen
import io.github.lionblaze55.aquilo.ui.LocationCard
import io.github.lionblaze55.aquilo.ui.UpdateCard
import io.github.lionblaze55.aquilo.ui.WeatherIcon
import io.github.lionblaze55.aquilo.ui.cards.AirQualityCard
import io.github.lionblaze55.aquilo.ui.cards.AlertBanner
import io.github.lionblaze55.aquilo.ui.cards.DailyCard
import io.github.lionblaze55.aquilo.ui.cards.Footer
import io.github.lionblaze55.aquilo.ui.cards.HourlyCard
import io.github.lionblaze55.aquilo.ui.cards.MoonCard
import io.github.lionblaze55.aquilo.ui.cards.NowcastCard
import io.github.lionblaze55.aquilo.ui.cards.RadarCard
import io.github.lionblaze55.aquilo.ui.cards.SunCard
import io.github.lionblaze55.aquilo.ui.day.DayScreen
import io.github.lionblaze55.aquilo.ui.home.Drawer
import io.github.lionblaze55.aquilo.ui.home.HomeActions
import io.github.lionblaze55.aquilo.ui.home.MoonSky
import io.github.lionblaze55.aquilo.ui.home.PlaceSky
import io.github.lionblaze55.aquilo.ui.home.WeatherPage
import io.github.lionblaze55.aquilo.ui.home.WelcomeScreen
import io.github.lionblaze55.aquilo.ui.moon.MoonHero
import io.github.lionblaze55.aquilo.ui.moon.MoonScreen
import io.github.lionblaze55.aquilo.ui.sky.Landscape
import io.github.lionblaze55.aquilo.ui.sky.WeatherBackground
import io.github.lionblaze55.aquilo.ui.sky.drawRealMoon
import io.github.lionblaze55.aquilo.ui.sky.skyGradient
import io.github.lionblaze55.aquilo.ui.tiles.TileGrid
import io.github.lionblaze55.aquilo.ui.tiles.TileKind
import io.github.lionblaze55.aquilo.ui.tiles.TileScreen
import io.github.lionblaze55.aquilo.work.Gadgetbridge
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every screen offline with Robolectric and compares it with the saved picture in
 * app/src/test/screens/ (see [Screens]). The pictures are also in app/build/screens/ to look at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule(order = 0) val clock = StoppedClock()
    @get:Rule(order = 1) val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<ComponentActivity>()

    /** Shows [content] full screen and compares it with the saved picture called [name]. */
    private fun shot(name: String, content: @Composable () -> Unit) { show(content); check(name) }

    /** Shows [content] full screen. A test can only do this once. */
    private fun show(content: @Composable () -> Unit) {
        Landscape.synchronous = true
        standInApp()
        // The test window has a theme of its own. Give it the app's colour behind everything.
        rule.activity.window.setBackgroundDrawableResource(R.color.splash_bg)
        rule.setContent { AquiloTheme { content() } }
        rule.waitForIdle()
    }

    /** Compares what's on screen now with the saved picture called [name]. */
    private fun check(name: String) {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        Screens.check(name, bmp)
    }

    private val actions = HomeActions({}, {}, {}, {}, { _, _ -> }, {}, {}, {}, { _, _ -> }, {}, {})

    /** A full weather page for [b] over its sky, as on the main screen. */
    private fun page(name: String, b: WeatherBundle, settings: AppSettings = Fixture.settings) = shot(name) {
        var glass by remember { mutableStateOf<ImageBitmap?>(null) }
        var moonGlass by remember { mutableStateOf<ImageBitmap?>(null) }
        var size by remember { mutableStateOf(IntSize.Zero) }
        Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
            PlaceSky(b, settings, animated = false) { glass = it }
            if (settings.moonMode) MoonSky(b, animated = false) { moonGlass = it }
            WeatherPage(b.place, b, settings, actions, refreshing = false, error = null, onRefresh = {},
                glass = glass?.let { Glass(it, size) }, moonGlass = moonGlass?.let { Glass(it, size) })
        }
    }

    /** Moves the clock to a local hour in Columbus. */
    private fun at(hour: Double) = clock.at(hour)

    /** Main page: partly cloudy morning with an alert. */
    @Test fun home_partly_day() { at(11.5); page("01_home_partly_day", Fixture.bundle(2, true, alerts = true)) }
    @Test fun home_rain_night() { at(23.0); page("02_home_rain_night", Fixture.bundle(63, false, rain = true)) }
    @Test fun home_clear_day() { at(13.0); page("03_home_clear_day", Fixture.bundle(0, true)) }
    @Test fun home_snow() { at(10.0); page("04_home_snow", Fixture.bundle(73, true)) }
    @Test fun home_cloudy() { at(14.0); page("04b_home_cloudy", Fixture.bundle(3, true)) }
    @Test fun home_sunset() { at(17.1); page("04c_home_sunset", Fixture.bundle(0, true)) }
    @Test fun home_clear_night() { at(22.0); page("04d_home_clear_night", Fixture.bundle(0, false)) }

    /** The cards further down the page (tall canvas). */
    @Test @Config(qualifiers = "w400dp-h2900dp-xhdpi")
    fun cards() {
        val b = Fixture.bundle(2, true, rain = true, alerts = true)
        val f = Fmt(Fixture.settings)
        shot("05_cards") {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(skyGradient(Sky.PARTLY, false, false)))) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AlertBanner(b, false) {}
                    HourlyCard(b, f, false)
                    NowcastCard(b, f, false)
                    DailyCard(b, f) {}
                    TileGrid(b, f)
                }
            }
        }
    }

    /** The last cards on the page. */
    @Test @Config(qualifiers = "w400dp-h1500dp-xhdpi")
    fun cards2() {
        val b = Fixture.bundle(2, false)
        shot("06_cards2") {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(skyGradient(Sky.PARTLY, true, false)))) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SunCard(b, false); AirQualityCard(b, Fixture.settings); MoonCard(b, false); RadarCard {}; Footer(b, false)
                }
            }
        }
    }

    /** The page behind every tile. A new tile is included by itself. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi")
    fun tilePages() {
        val b = Fixture.bundle(2, true)
        var kind by mutableStateOf(TileKind.entries.first())
        show { key(kind) { TileScreen(b, Fixture.settings, kind) {} } }
        // Checks all of them before failing, so one run gives every picture that changed.
        val failed = TileKind.entries.mapNotNull {
            kind = it
            rule.waitForIdle()
            runCatching { check("18_detail_${it.name.lowercase()}") }.exceptionOrNull()?.message
        }
        assertEquals("", failed.joinToString("\n"))
    }

    /** The visibility page when the forecast has no visibility at all. */
    @Test fun detailNoData() {
        val b = Fixture.bundle(2, true).let { it.copy(hourly = it.hourly.map { h -> h.copy(visibility = Double.NaN) }) }
        shot("18_detail_nodata") { TileScreen(b, Fixture.settings, TileKind.VISIBILITY) {} }
    }

    /** The update popup, ready and while downloading. */
    @Test fun updatePopup() {
        val r = AppUpdater.Release("1.4.0",
            "• A built-in updater checks for new versions when the app opens.\n• Fixed the app crashing in the background.", "", "", 0)
        shot("19_update") {
            Column(Modifier.background(Color(0xFF3B5B8A)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)) {
                UpdateCard(r, "1.3.6", true, false, 0f, null, {}, {}, {})
                UpdateCard(r, "1.3.6", true, true, 0.42f, null, {}, {}, {})
                UpdateCard(r, "1.3.6", true, false, 1f, null, {}, {}, {}, ready = true)
            }
        }
    }

    /** The sun page during polar night, when there's no sunrise or sunset. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailPolarNight() {
        val b = Fixture.bundle(2, true).let { b ->
            b.copy(place = b.place.copy(name = "Tromsø", lat = 69.65, lon = 18.96), daily = b.daily.map {
                val m = it.date.atStartOfDay(b.zone).toEpochSecond(); it.copy(sunrise = m, sunset = m, daylightSec = 0.0) })
        }
        shot("18_detail_polar") { TileScreen(b, Fixture.settings, TileKind.SUN) {} }
    }

    /** Day details screen. */
    @Test @Config(qualifiers = "w400dp-h1700dp-xhdpi")
    fun day() { val b = Fixture.bundle(2, true); shot("07_day") { DayScreen(b, Fixture.settings, 3) {} } }

    /** A rainy day that turns to snow at night, with large text. The longest names have to fit. */
    @Test @Config(qualifiers = "w400dp-h1000dp-xhdpi", fontScale = 1.3f)
    fun mixedDay() {
        val b = Fixture.bundle(2, true).let { b -> b.copy(daily = b.daily.map { it.copy(code = Conditions.RAIN_SOME_SNOW, nightCode = Conditions.SNOW_SOME_RAIN) }) }
        shot("07b_mixed_day") { DayScreen(b, Fixture.settings, 3) {} }
    }

    /** No name of a kind of weather is cut off on the day page or in the list of places, even with large text. */
    @Test @Config(qualifiers = "w360dp-h1200dp-xhdpi", fontScale = 1.3f)
    fun namesFit() {
        var code by mutableIntStateOf(Fixture.codes[0])
        var screen by mutableIntStateOf(0)
        show {
            val b = Fixture.bundle(code, true).let { b -> b.copy(daily = b.daily.map { it.copy(code = code, nightCode = code, allDayCode = code) }) }
            key(code, screen) {
                if (screen == 0) DayScreen(b, Fixture.settings, 3) {}
                else Box(Modifier.padding(horizontal = 12.dp).height(108.dp)) { LocationCard(b.place, b, Fmt(Fixture.settings), false, false, false, Modifier, {}, {}) }
            }
        }
        val cut = mutableSetOf<String>()
        for (s in 0..1) for (c in Fixture.codes) {
            screen = s; code = c
            rule.waitForIdle()
            rule.onAllNodes(hasText(if (s == 0) Conditions.describe(c) else Conditions.shortName(c), substring = true), useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
                val layout = mutableListOf<TextLayoutResult>()
                val _ = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layout)
                if (layout.any { it.isLineEllipsized(it.lineCount - 1) || it.getLineEnd(it.lineCount - 1) < it.layoutInput.text.length }) cut += "${listOf("day page", "places")[s]}: ${layout[0].layoutInput.text}"
            }
        }
        assertEquals("These are cut off", emptyList<String>(), cut.toList())
    }

    /** Saved places list. */
    @Test
    fun locations() {
        val list = listOf(Fixture.bundle(2, true), Fixture.bundle(63, false, "London", current = false),
            Fixture.bundle(0, true, "Phoenix", current = false), Fixture.bundle(73, true, "Denver", current = false))
        val f = Fmt(Fixture.settings)
        shot("08_locations") {
            ListScreen("Manage locations", {}) {
                item {
                    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        list.forEachIndexed { i, b -> Box(Modifier.height(108.dp)) { LocationCard(b.place, b, f, false, i == 3, i == 3,
                            Modifier, {}, {}) } }
                    }
                }
            }
        }
    }

    /** Every weather icon, on blue and on white like the white widgets. */
    @Test
    fun icons() = shot("09_icons") {
        Column(Modifier.fillMaxSize().background(Color(0xFF3B6FB0))) {
            listOf(Color.Transparent, Color.White).forEach { background ->
                Column(Modifier.fillMaxWidth().background(background)) {
                    IconKind.values().toList().chunked(7).forEach { row ->
                        Row { row.forEach { WeatherIcon(it, Modifier.width(56.dp).height(66.dp)) } }
                    }
                }
            }
        }
    }

    /** Weather alert details. */
    @Test
    fun alerts() { val b = Fixture.bundle(73, true, alerts = true); shot("10_alerts") { AlertsScreen(b) {} } }

    /** First-run welcome screen. */
    @Test fun welcome() = shot("11_welcome") { WelcomeScreen({}, {}, animated = false) }

    /** The side drawer. */
    @Test
    fun drawer() {
        val list = listOf(Fixture.bundle(2, true), Fixture.bundle(63, false, "London", current = false),
            Fixture.bundle(0, true, "Phoenix", current = false))
        shot("12_drawer") {
            Box(Modifier.fillMaxSize().background(Color(0xFF1F3A63))) {
                Drawer(list.map { it.place }, list.associateBy { it.place.id }, Fixture.settings, 0, actions, {}, { it() }, {}, {})
            }
        }
    }

    /** Writes the Gadgetbridge broadcast payload to a JSON file for inspection. */
    @Test
    fun gadgetbridgePayload() {
        val b = Fixture.bundle(2, true, rain = true)
        val o = Gadgetbridge.spec(b, withHourly = true)
        File("build/screens").mkdirs(); File("build/screens/gadgetbridge.json").writeText(o.toString(2))
        org.junit.Assert.assertEquals(280, o.getInt("currentTemp"))          // 7 °C → 280 K
        org.junit.Assert.assertEquals(802, o.getInt("currentConditionCode"))  // WMO 2 → OWM 802
        org.junit.Assert.assertTrue(o.getJSONArray("forecasts").length() >= 9)
        org.junit.Assert.assertEquals(24, o.getJSONArray("hourly").length())
    }

    /** Every weather type's sky at several times of day, in a grid. */
    @Test @Config(qualifiers = "w720dp-h1320dp-mdpi")
    fun skies() {
        /** One tile in the skies grid: its label, weather, sun altitude and sun position. */
        data class Cell(val label: String, val sky: Sky, val alt: Float, val pos: Float)
        val cells = listOf(
            Cell("Clear · noon", Sky.CLEAR, 45f, 0.5f), Cell("Clear · morning", Sky.CLEAR, 12f, 0.2f), Cell("Clear · golden", Sky.CLEAR, 3f, 0.92f),
            Cell("Clear · dusk", Sky.CLEAR, -3f, 1f), Cell("Clear · blue hour", Sky.CLEAR, -9f, 1f), Cell("Clear · night", Sky.CLEAR, -25f, 0.5f),
            Cell("Partly · day", Sky.PARTLY, 30f, 0.4f), Cell("Partly · golden", Sky.PARTLY, 4f, 0.1f), Cell("Partly · night", Sky.PARTLY,
                -20f, 0.5f),
            Cell("Cloudy · day", Sky.CLOUDY, 30f, 0.5f), Cell("Rain · day", Sky.RAIN, 25f, 0.5f), Cell("Rain · night", Sky.RAIN, -20f, 0.5f),
            Cell("Thunder", Sky.THUNDER, 20f, 0.5f), Cell("Snow · day", Sky.SNOW, 20f, 0.5f), Cell("Fog · morning", Sky.FOG, 6f, 0.3f),
        )
        shot("14_skies") {
            Column(Modifier.fillMaxSize().background(Color.Black)) {
                cells.chunked(6).forEach { row ->
                    Row {
                        row.forEach { c ->
                            Box(Modifier.width(120.dp).height(260.dp).padding(2.dp)) {
                                WeatherBackground(c.sky, c.alt < -6f, false, animated = false, sunAlt = c.alt, sunPos = c.pos, moonPhase = 0.35f)
                                Column(Modifier.padding(8.dp)) {
                                    Text(c.label, color = Color.White, fontSize = TextUnit(10f, TextUnitType.Sp))
                                    Text("21°", color = Color.White, fontSize = TextUnit(34f, TextUnitType.Sp),
                                        modifier = Modifier.padding(top = 70.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Rain and snow at light, moderate and heavy rates side by side. */
    @Test
    fun precipLevels() {
        val cells = listOf(Sky.RAIN to 0.3, Sky.RAIN to 2.5, Sky.RAIN to 10.0, Sky.SNOW to 0.2, Sky.SNOW to 1.0, Sky.SNOW to 4.0)
        shot("14b_precip_levels") {
            Column(Modifier.fillMaxSize().background(Color.Black)) {
                cells.chunked(3).forEach { row ->
                    Row {
                        row.forEach { (sky, rate) ->
                            Box(Modifier.width(130.dp).height(280.dp).padding(2.dp)) {
                                WeatherBackground(sky, false, false, animated = false, sunAlt = 25f, precipRate = rate)
                                Text("$rate mm/h", color = Color.White, modifier = Modifier.padding(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    /** Moon mode at the top of the page. */
    @Test fun moonMode() {
        val b = Fixture.bundle(0, false)
        page("15_moon_mode", b, Fixture.settings.copy(moonMode = true))
    }

    /** Moon mode with Moon lover's bar at night. */
    @Test fun moonModeLover() {
        at(21.0)
        val b = Fixture.bundle(0, false)
        page("15g_moon_mode_lover", b, Fixture.settings.copy(moonMode = true, moonLover = true))
    }

    /** Moon mode in the daytime (clear Moon mode sky, daytime moon). */
    @Test fun moonModeDay() {
        at(12.5)
        val b = Fixture.bundle(0, true)
        page("15f_moon_mode_day", b, Fixture.settings.copy(moonMode = true))
    }

    /** The moon view opened from the Moon card. */
    @Test fun moonView() {
        val b = Fixture.bundle(0, false)
        shot("15c_moon_view") { MoonScreen(b, Fixture.settings, onBack = {}) }
    }

    /** Moon lover with the Energy section open over the moon. */
    @Test fun moonViewLoverOpen() {
        val b = Fixture.bundle(0, false)
        shot("15e_moon_view_lover_open") {
            Box(Modifier.fillMaxSize()) {
                WeatherBackground(Sky.CLEAR, true, false, animated = false, sunAlt = -18f)
                MoonHero(b, Fixture.settings.distUnit, Dp.Unspecified, 0f, {},
                    daylight = 0f, lore = true, loreOpen = 1)
            }
        }
    }

    /** Moon lover on a night with long headlines, to check they fit. */
    @Test fun moonViewLoverLongNames() {
        // Mid-June: Strawberry moon, and whatever sign and festival that brings, to check long
        // headlines are shown whole.
        at(21.0)
        val b = Fixture.bundle(0, false)
        val today = java.time.LocalDate.of(2026, 12, 18)
        val days = java.time.temporal.ChronoUnit.DAYS.between(today,
            today.withMonth(6).withDayOfMonth(20).let { if (it.isBefore(today)) it.plusYears(1) else it }).toFloat()
        shot("15h_moon_lover_long") {
            Box(Modifier.fillMaxSize()) {
                WeatherBackground(Sky.CLEAR, true, false, animated = false, sunAlt = -18f)
                MoonHero(b, Fixture.settings.distUnit, Dp.Unspecified, days.coerceAtMost(29f), {},
                    daylight = 0f, lore = true)
            }
        }
    }

    /** Moon lover with a large system font and "This moon" open. */
    @Test @Config(fontScale = 1.3f)
    fun moonViewLoverBigFont() {
        // Larger system font, with "This moon" open: the bar must stay tidy and the panel readable.
        val b = Fixture.bundle(0, false)
        shot("15i_moon_lover_big_font") {
            Box(Modifier.fillMaxSize()) {
                WeatherBackground(Sky.CLEAR, true, false, animated = false, sunAlt = -18f)
                MoonHero(b, Fixture.settings.distUnit, Dp.Unspecified, 0f, {},
                    daylight = 0f, lore = true, loreOpen = 0)
            }
        }
    }

    /** Moon lover's bar, nothing open. */
    @Test fun moonViewLover() {
        val b = Fixture.bundle(0, false)
        shot("15d_moon_view_lover") { MoonScreen(b, Fixture.settings.copy(moonLover = true), onBack = {}) }
    }

    /** The moon render through a whole cycle. */
    @Test @Config(qualifiers = "w720dp-h200dp-mdpi")
    fun moonPhases() = shot("16_moon_phases") {
        Canvas(Modifier.fillMaxSize().background(Color(0xFF0A1330))) {
            for (i in 0 until 8) {
                val ph = 0.03f + i * 0.125f
                drawRealMoon(ph, Offset(size.width * (i + 0.5f) / 8f, size.height / 2), 36f, 1f, 0f)
            }
        }
    }

    /** Day details skies for each weather type. */
    @Test @Config(qualifiers = "w1240dp-h860dp-xhdpi")
    fun daySkies() = shot("17_day_skies") {
        Row(Modifier.fillMaxSize()) {
            listOf(Triple(Sky.PARTLY, 35f, 0.35f), Triple(Sky.CLOUDY, 30f, 0.5f), Triple(Sky.RAIN, 20f, 0.5f)).forEach { (sky, alt, pos) ->
                Box(Modifier.width(410.dp).fillMaxSize().padding(2.dp)) {
                    WeatherBackground(sky, false, false, animated = false, sunAlt = alt, sunPos = pos)
                }
            }
        }
    }
}
