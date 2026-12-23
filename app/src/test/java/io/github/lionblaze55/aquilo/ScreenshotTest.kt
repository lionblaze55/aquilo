package io.github.lionblaze55.aquilo

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.aquilo.data.*
import io.github.lionblaze55.aquilo.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin

/**
 * Made-up weather for the screenshot tests: a full bundle for any weather code, day or night,
 * with optional rain nowcast and alerts. No network involved.
 */
object Fixture {
    val zone: ZoneId = ZoneId.of("America/New_York")
    val settings = AppSettings(TempUnit.F, WindUnit.MPH, PressureUnit.INHG, PrecipUnit.IN, DistUnit.MI, AqiScale.US, motion = Motion.OFF)

    /** A complete forecast for one place with weather [code], built from smooth curves. */
    fun bundle(code: Int, isDay: Boolean, name: String = "Columbus", rain: Boolean = false, alerts: Boolean = false, current: Boolean = true): WeatherBundle {
        val place = Place(if (current) Place.CURRENT_ID else name, name, "Ohio", "United States", "US", 39.96, -83.0, isCurrent = current)
        val start = LocalDate.now(zone).minusDays(1)
        val days = (0 until 15).map { start.plusDays(it.toLong()) }
        val codes = listOf(2, 3, 61, 1, 0, 71, 3, 80, 2, 95, 0, 1, 3, 63, 2)
        val hourly = mutableListOf<HourlyPoint>()
        days.forEachIndexed { di, d ->
            val m = d.atStartOfDay(zone).toEpochSecond()
            for (h in 0 until 24) {
                val t = 4 + di % 4 + 7 * sin((h - 9) / 24.0 * 2 * PI)
                val c = if (h in 13..17 && codes[di] >= 61) codes[di] else if (h % 5 == 0) 3 else codes[di].coerceAtMost(3)
                hourly += HourlyPoint(m + h * 3600L, t, t - 3, 60 + h, t - 5, if (c >= 61) 70 else (h * 3) % 25, if (c >= 61) 1.2 else 0.0, 0.0,
                    c, 50, 18000.0, 12.0 + h % 7, 230, 25.0, if (h in 9..15) 3.0 else 0.0, h in 8..16, 1016.0 - di)
            }
        }
        val daily = days.mapIndexed { i, d ->
            val m = d.atStartOfDay(zone).toEpochSecond()
            DailyPoint(d, codes[i], if (i % 3 == 0) 0 else 2, 9.0 + i % 5, 0.0 - i % 3, 8.0, -3.0, m + 7 * 3600 + 48 * 60 - i * 30,
                m + 17 * 3600 + 3 * 60 + i * 20, 33300.0 + i * 50, 3.0, if (codes[i] >= 61) 4.0 else 0.0, 0.0, listOf(10, 20, 80, 0, 5, 60, 30, 70, 15, 90, 0, 5, 20, 75, 10)[i], 22.0, 40.0, 240, 18000.0)
        }
        val now = Instant.now().epochSecond
        val minutely = (-4 until 12).map { MinutelyPoint(now - now % 900 + it * 900L, if (rain && it in 2..7) listOf(0.2, 0.6, 1.1, 0.8, 0.4, 0.1)[it - 2] else 0.0) }
        val cur = CurrentWeather(now, 7.0, 4.5, 72, 2.0, isDay, code, 60, 1017.0, 14.0, 225, 28.0, 16000.0, 0.0, 2.0)
        val air = AirQuality(38, 22, 7.0, 12.0, 54.0, 9.0, 1.0, 210.0, emptyMap(), (0 until 30).map { now + it * 3600L to 30 + (it * 7) % 45 }, emptyList())
        val al = if (alerts) listOf(WeatherAlert("a1", "Winter Weather Advisory", "Winter Weather Advisory until 7 AM", "Moderate",
            "Snow expected. Total accumulations of 2 to 4 inches.\n\nPlan on slippery road conditions.", "Slow down and use caution while traveling.", "NWS Wilmington OH", now, now + 50000)) else emptyList()
        return WeatherBundle(place, System.currentTimeMillis() - 4 * 60000, "America/New_York", -18000, "best_match", cur, hourly, daily, minutely, air, al)
    }
}

/**
 * Renders every screen offline with Robolectric and saves PNGs to app/build/screens/. They're
 * for looking at, not pixel comparison: a quick way to see every screen after a change.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** Renders [content] full screen and saves it as app/build/screens/[name].png. */
    private fun shot(name: String, content: @Composable () -> Unit) {
        io.github.lionblaze55.aquilo.ui.Landscape.synchronous = true
        io.github.lionblaze55.aquilo.ui.MoonRender.context = androidx.test.core.app.ApplicationProvider.getApplicationContext()
        rule.setContent { AquiloTheme { content() } }
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val actions = HomeActions({}, {}, {}, { _, _ -> }, {}, {}, {})

    /** A full weather page for [b], with the shared sky behind it. */
    private fun page(name: String, b: WeatherBundle) = shot(name) {
        WeatherPage(b.place, b, Fixture.settings, 0, 3, true, false, null, {}, actions)
    }

    /** Pins the sky clock to a local hour in Columbus (UTC-5) today. */
    private fun at(hour: Double) {
        val day = java.time.LocalDate.now(java.time.ZoneOffset.ofHours(-5)).atStartOfDay(java.time.ZoneOffset.ofHours(-5)).toEpochSecond() * 1000
        io.github.lionblaze55.aquilo.ui.skyClockOverride = day + (hour * 3_600_000).toLong()
    }
    /** Unpins the sky's clock after each test. */
    @org.junit.After fun resetClock() { io.github.lionblaze55.aquilo.ui.skyClockOverride = null }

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
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(skyGradient(Sky.PARTLY, false, false)))) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AlertBanner(b, f, false) {}
                    HourlyCard(b, f, false)
                    NowcastCard(b, f, false)
                    DailyCard(b, f) {}
                    DetailTiles(b, f)
                }
            }
        }
    }

    /** The last cards on the page. */
    @Test @Config(qualifiers = "w400dp-h1500dp-xhdpi")
    fun cards2() {
        val b = Fixture.bundle(2, false)
        shot("06_cards2") {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(skyGradient(Sky.PARTLY, true, false)))) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SunCard(b, false); AirQualityCard(b, Fixture.settings); MoonCard(b, false); RadarCard {}; Footer(b, false)
                }
            }
        }
    }

    /** Renders one tile's detail page as 18_detail_<kind>.png. */
    private fun detail(kind: io.github.lionblaze55.aquilo.ui.Detail) {
        val b = Fixture.bundle(2, true)
        shot("18_detail_${kind.name.lowercase()}") { io.github.lionblaze55.aquilo.ui.DetailScreen(b, Fixture.settings, kind) {} }
    }

    /** The uv detail page. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailUv() = detail(io.github.lionblaze55.aquilo.ui.Detail.UV)
    /** The humidity detail page. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailHumidity() = detail(io.github.lionblaze55.aquilo.ui.Detail.HUMIDITY)
    /** The wind detail page. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailWind() = detail(io.github.lionblaze55.aquilo.ui.Detail.WIND)
    /** The feels detail page. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailFeels() = detail(io.github.lionblaze55.aquilo.ui.Detail.FEELS)
    /** The pressure detail page. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailPressure() = detail(io.github.lionblaze55.aquilo.ui.Detail.PRESSURE)
    /** The visibility detail page. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailVisibility() = detail(io.github.lionblaze55.aquilo.ui.Detail.VISIBILITY)
    /** The precip detail page. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailPrecip() = detail(io.github.lionblaze55.aquilo.ui.Detail.PRECIP)
    /** The sunshine detail page. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailSunshine() = detail(io.github.lionblaze55.aquilo.ui.Detail.SUNSHINE)
    /** The sun detail page. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailSun() = detail(io.github.lionblaze55.aquilo.ui.Detail.SUN)
    /** The air detail page. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailAir() = detail(io.github.lionblaze55.aquilo.ui.Detail.AIR)

    /** The visibility page when the forecast has no visibility at all. */
    @Test fun detailNoData() {
        val b = Fixture.bundle(2, true).let { it.copy(hourly = it.hourly.map { h -> h.copy(visibility = Double.NaN) }) }
        shot("18_detail_nodata") { io.github.lionblaze55.aquilo.ui.DetailScreen(b, Fixture.settings, io.github.lionblaze55.aquilo.ui.Detail.VISIBILITY) {} }
    }

    /** The update popup, ready and while downloading. */
    @Test fun updatePopup() {
        val r = io.github.lionblaze55.aquilo.data.AppUpdater.Release("1.4.0",
            "• A built-in updater checks for new versions when the app opens.\n• Fixed the app crashing in the background.", "", "", 0)
        shot("19_update") {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF3B5B8A)).padding(20.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp)) {
                io.github.lionblaze55.aquilo.ui.UpdateCard(r, "1.3.6", true, false, 0f, null, {}, {}, {})
                io.github.lionblaze55.aquilo.ui.UpdateCard(r, "1.3.6", true, true, 0.42f, null, {}, {}, {})
                io.github.lionblaze55.aquilo.ui.UpdateCard(r, "1.3.6", true, false, 1f, null, {}, {}, {}, ready = true)
            }
        }
    }

    /** The sun page during polar night, when there's no sunrise or sunset. */
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun detailPolarNight() {
        val b = Fixture.bundle(2, true).let { b ->
            b.copy(place = b.place.copy(name = "Tromsø", lat = 69.65, lon = 18.96), daily = b.daily.map {
                val m = it.date.atStartOfDay(b.zone).toEpochSecond(); it.copy(sunrise = m, sunset = m, daylightSec = 0.0) })
        }
        shot("18_detail_polar") { io.github.lionblaze55.aquilo.ui.DetailScreen(b, Fixture.settings, io.github.lionblaze55.aquilo.ui.Detail.SUN) {} }
    }

    /** Day details screen. */
    @Test @Config(qualifiers = "w400dp-h1700dp-xhdpi")
    fun day() { val b = Fixture.bundle(2, true); shot("07_day") { DayDetailScreen(b, Fixture.settings, 3) {} } }

    /** Saved places list. */
    @Test
    fun locations() {
        val list = listOf(Fixture.bundle(2, true), Fixture.bundle(63, false, "London", current = false), Fixture.bundle(0, true, "Phoenix", current = false), Fixture.bundle(73, true, "Denver", current = false))
        val f = Fmt(Fixture.settings)
        shot("08_locations") {
            ListScreen("Manage locations", {}) {
                item {
                    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        list.forEachIndexed { i, b -> Box(Modifier.height(108.dp)) { LocationCard(b.place, b, f, false, i == 3, i == 3, Modifier, {}, {}) } }
                    }
                }
            }
        }
    }

    /** Every weather icon, day and night. */
    @Test
    fun icons() = shot("09_icons") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF3B6FB0))) {
            Column {
                IconKind.values().toList().chunked(5).forEach { row ->
                    androidx.compose.foundation.layout.Row { row.forEach { WeatherIcon(it, Modifier.width(80.dp).height(80.dp)) } }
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
        val list = listOf(Fixture.bundle(2, true), Fixture.bundle(63, false, "London", current = false), Fixture.bundle(0, true, "Phoenix", current = false))
        shot("12_drawer") {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF1F3A63))) {
                AquiloDrawer(list.map { it.place }, list.associateBy { it.place.id }, Fixture.settings, 0, {}, { it() }, actions, {}, {})
            }
        }
    }

    /** Writes the Gadgetbridge broadcast payload to a JSON file for inspection. */
    @Test
    fun gadgetbridgePayload() {
        val b = Fixture.bundle(2, true, rain = true)
        val o = io.github.lionblaze55.aquilo.work.Gadgetbridge.spec(b, withHourly = true)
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
            Cell("Partly · day", Sky.PARTLY, 30f, 0.4f), Cell("Partly · golden", Sky.PARTLY, 4f, 0.1f), Cell("Partly · night", Sky.PARTLY, -20f, 0.5f),
            Cell("Cloudy · day", Sky.CLOUDY, 30f, 0.5f), Cell("Rain · day", Sky.RAIN, 25f, 0.5f), Cell("Rain · night", Sky.RAIN, -20f, 0.5f),
            Cell("Thunder", Sky.THUNDER, 20f, 0.5f), Cell("Snow · day", Sky.SNOW, 20f, 0.5f), Cell("Fog · morning", Sky.FOG, 6f, 0.3f),
        )
        shot("14_skies") {
            Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                cells.chunked(6).forEach { row ->
                    androidx.compose.foundation.layout.Row {
                        row.forEach { c ->
                            Box(Modifier.width(120.dp).height(260.dp).padding(2.dp)) {
                                WeatherBackground(c.sky, c.alt < -6f, false, animated = false, sunAlt = c.alt, sunPos = c.pos, moonPhase = 0.35f)
                                Column(Modifier.padding(8.dp)) {
                                    androidx.compose.material3.Text(c.label, color = androidx.compose.ui.graphics.Color.White, fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp))
                                    androidx.compose.material3.Text("21°", color = androidx.compose.ui.graphics.Color.White, fontSize = androidx.compose.ui.unit.TextUnit(34f, androidx.compose.ui.unit.TextUnitType.Sp), modifier = Modifier.padding(top = 70.dp))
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
            Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                cells.chunked(3).forEach { row ->
                    androidx.compose.foundation.layout.Row {
                        row.forEach { (sky, rate) ->
                            Box(Modifier.width(130.dp).height(280.dp).padding(2.dp)) {
                                WeatherBackground(sky, false, false, animated = false, sunAlt = 25f, precipRate = rate)
                                androidx.compose.material3.Text("$rate mm/h", color = androidx.compose.ui.graphics.Color.White, modifier = Modifier.padding(8.dp))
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
        shot("15_moon_mode") { WeatherPage(b.place, b, Fixture.settings.copy(moonMode = true), 0, 3, true, false, null, {}, actions) }
    }

    /** Moon mode with Moon lover's bar at night. */
    @Test fun moonModeLover() {
        at(21.0)
        val b = Fixture.bundle(0, false)
        shot("15g_moon_mode_lover") { WeatherPage(b.place, b, Fixture.settings.copy(moonMode = true, moonLover = true), 0, 3, true, false, null, {}, actions) }
    }

    /** Moon mode in the daytime (clear Moon mode sky, daytime moon). */
    @Test fun moonModeDay() {
        at(12.5)
        val b = Fixture.bundle(0, true)
        shot("15f_moon_mode_day") { WeatherPage(b.place, b, Fixture.settings.copy(moonMode = true), 0, 3, true, false, null, {}, actions) }
    }

    /** The moon view opened from the Moon card. */
    @Test fun moonView() {
        val b = Fixture.bundle(0, false)
        shot("15c_moon_view") { io.github.lionblaze55.aquilo.ui.MoonScreen(b, Fixture.settings, onBack = {}) }
    }

    /** Moon lover with the Energy section open over the moon. */
    @Test fun moonViewLoverOpen() {
        val b = Fixture.bundle(0, false)
        shot("15e_moon_view_lover_open") {
            Box(Modifier.fillMaxSize()) {
                io.github.lionblaze55.aquilo.ui.WeatherBackground(Sky.CLEAR, true, false, animated = false, sunAlt = -18f)
                io.github.lionblaze55.aquilo.ui.MoonHero(b, Fixture.settings.distUnit, androidx.compose.ui.unit.Dp.Unspecified, 0f, {},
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
        val days = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), java.time.LocalDate.now().withMonth(6).withDayOfMonth(20).let { if (it.isBefore(java.time.LocalDate.now())) it.plusYears(1) else it }).toFloat()
        shot("15h_moon_lover_long") {
            Box(Modifier.fillMaxSize()) {
                io.github.lionblaze55.aquilo.ui.WeatherBackground(Sky.CLEAR, true, false, animated = false, sunAlt = -18f)
                io.github.lionblaze55.aquilo.ui.MoonHero(b, Fixture.settings.distUnit, androidx.compose.ui.unit.Dp.Unspecified, days.coerceAtMost(29f), {},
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
                io.github.lionblaze55.aquilo.ui.WeatherBackground(Sky.CLEAR, true, false, animated = false, sunAlt = -18f)
                io.github.lionblaze55.aquilo.ui.MoonHero(b, Fixture.settings.distUnit, androidx.compose.ui.unit.Dp.Unspecified, 0f, {},
                    daylight = 0f, lore = true, loreOpen = 0)
            }
        }
    }

    /** Moon lover's bar, nothing open. */
    @Test fun moonViewLover() {
        val b = Fixture.bundle(0, false)
        shot("15d_moon_view_lover") { io.github.lionblaze55.aquilo.ui.MoonScreen(b, Fixture.settings.copy(moonLover = true), onBack = {}) }
    }

    /** The moon render through a whole cycle. */
    @Test @Config(qualifiers = "w720dp-h200dp-mdpi")
    fun moonPhases() = shot("16_moon_phases") {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF0A1330))) {
            for (i in 0 until 8) {
                val ph = 0.03f + i * 0.125f
                drawRealMoon(ph, androidx.compose.ui.geometry.Offset(size.width * (i + 0.5f) / 8f, size.height / 2), 36f, 1f, 0f)
            }
        }
    }

    /** Day details skies for each weather type. */
    @Test @Config(qualifiers = "w1240dp-h860dp-xhdpi")
    fun daySkies() = shot("17_day_skies") {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
            listOf(Triple(Sky.PARTLY, 35f, 0.35f), Triple(Sky.CLOUDY, 30f, 0.5f), Triple(Sky.RAIN, 20f, 0.5f)).forEach { (sky, alt, pos) ->
                Box(Modifier.width(410.dp).fillMaxSize().padding(2.dp)) {
                    WeatherBackground(sky, false, false, animated = false, sunAlt = alt, sunPos = pos)
                }
            }
        }
    }
}
