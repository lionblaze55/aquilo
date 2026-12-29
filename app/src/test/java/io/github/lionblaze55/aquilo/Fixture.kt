/*
 * Made-up weather and a stopped clock, shared by the tests.
 */
package io.github.lionblaze55.aquilo

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.lionblaze55.aquilo.data.*
import io.github.lionblaze55.aquilo.data.AirQuality
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.AqiScale
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.CurrentWeather
import io.github.lionblaze55.aquilo.data.DailyPoint
import io.github.lionblaze55.aquilo.data.DistUnit
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.MinutelyPoint
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.PrecipUnit
import io.github.lionblaze55.aquilo.data.PressureUnit
import io.github.lionblaze55.aquilo.data.TempUnit
import io.github.lionblaze55.aquilo.data.WeatherAlert
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.WindUnit
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin
import org.junit.rules.ExternalResource

/**
 * Stops [Clock] on Friday 18 December 2026 in Columbus, at 2 PM unless a test picks another hour
 * with [at]. Without this the screenshots would change every day.
 */
class StoppedClock : ExternalResource() {
    override fun before() = at(14.0)
    override fun after() { Clock.fixedMs = null }

    /** Moves the clock to [hour] (17.5 is 5:30 PM) on [date]. */
    fun at(hour: Double, date: LocalDate = LocalDate.of(2026, 12, 18)) {
        Clock.fixedMs = date.atStartOfDay(Fixture.zone).toInstant().toEpochMilli() + (hour * 3_600_000).toLong()
    }
}

/**
 * Made-up weather for the screenshot tests: a full bundle for any weather code, day or night,
 * with optional rain nowcast and alerts. No network involved.
 */
object Fixture {
    val zone: ZoneId = ZoneId.of("America/New_York")
    val settings = AppSettings(TempUnit.F, WindUnit.MPH, PressureUnit.INHG, PrecipUnit.IN, DistUnit.MI, AqiScale.US, motion = Motion.OFF)

    /** Every weather code with a name of its own. */
    val codes = listOf(0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96,
        Conditions.RAIN_SOME_SNOW, Conditions.SNOW_SOME_RAIN)

    /** A complete forecast for one place with weather [code], built from smooth curves. */
    fun bundle(code: Int, isDay: Boolean, name: String = "Columbus", rain: Boolean = false, alerts: Boolean = false,
        current: Boolean = true): WeatherBundle {
        val place = Place(if (current) Place.CURRENT_ID else name, name, "Ohio", "United States", "US", 39.96, -83.0, isCurrent = current)
        val start = Clock.instant().atZone(zone).toLocalDate().minusDays(1)
        val days = (0 until 15).map { start.plusDays(it.toLong()) }
        val dayCodes = listOf(2, 3, 61, 1, 0, Conditions.RAIN_SOME_SNOW, 3, 80, 2, 95, 0, 1, 3, 63, 2)
        val hourly = mutableListOf<HourlyPoint>()
        days.forEachIndexed { di, d ->
            val m = d.atStartOfDay(zone).toEpochSecond()
            for (h in 0 until 24) {
                val t = 4 + di % 4 + 7 * sin((h - 9) / 24.0 * 2 * PI)
                val c = if (h in 13..17 && dayCodes[di] >= 61) dayCodes[di] else if (h % 5 == 0) 3 else dayCodes[di].coerceAtMost(3)
                hourly += HourlyPoint(m + h * 3600L, t, t - 3, 60 + h, t - 5, if (c >= 61) 70 else (h * 3) % 25, if (c >= 61) 1.2 else 0.0, 0.0,
                    c, 50, 18000.0, 12.0 + h % 7, 230, 25.0, if (h in 9..15) 3.0 else 0.0, h in 8..16, 1016.0 - di)
            }
        }
        val daily = days.mapIndexed { i, d ->
            val m = d.atStartOfDay(zone).toEpochSecond()
            DailyPoint(d, dayCodes[i], if (i % 3 == 0) 0 else 2, 9.0 + i % 5, 0.0 - i % 3, 8.0, -3.0, m + 7 * 3600 + 48 * 60 - i * 30,
                m + 17 * 3600 + 3 * 60 + i * 20, 33300.0 + i * 50, 3.0, if (dayCodes[i] >= 61) 4.0 else 0.0, 0.0, listOf(10, 20, 80, 0, 5, 60,
                    30, 70, 15, 90, 0, 5, 20, 75, 10)[i], 22.0, 40.0, 240, 18000.0)
        }
        val now = Clock.nowSec()
        val minutely = (-4 until 12).map { MinutelyPoint(now - now % 900 + it * 900L,
            if (rain && it in 2..7) listOf(0.2, 0.6, 1.1, 0.8, 0.4, 0.1)[it - 2] else 0.0) }
        val cur = CurrentWeather(now, 7.0, 4.5, 72, 2.0, isDay, code, 60, 1017.0, 14.0, 225, 28.0, 16000.0, 0.0, 2.0)
        val today = Clock.instant().atZone(zone).toLocalDate().atStartOfDay(zone).toEpochSecond()
        val air = AirQuality(38, 22, 7.0, 12.0, 54.0, 9.0, 1.0, 210.0, emptyMap(),
            (0 until 48).map { today + it * 3600L to 30 + (it * 7) % 45 }, emptyList())
        val al = if (alerts) listOf(WeatherAlert("a1", "Winter Weather Advisory", "Winter Weather Advisory until 7 AM", "Moderate",
            "Snow expected. Total accumulations of 2 to 4 inches.\n\nPlan on slippery road conditions.", "Slow down and use caution while traveling.", "NWS Wilmington OH", now, now + 50000)) else emptyList()
        return WeatherBundle(place, Clock.nowMs() - 4 * 60000, "America/New_York", -18000, "best_match", cur, hourly, daily, minutely, air, al)
    }
}

/**
 * An [AquiloApp] for tests that need its settings and places. Call onCreate() on it to also do what
 * the app does when it starts.
 */
fun standInApp(): AquiloApp {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val app = AquiloApp()
    ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java).apply { isAccessible = true }.invoke(app, ctx)
    AquiloApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
    return app
}

/** Sets up background jobs that only run when a test says so. */
class BackgroundJobs : ExternalResource() {
    override fun before() {
        val direct = SynchronousExecutor()
        val config = Configuration.Builder().setExecutor(direct).setTaskExecutor(direct).build()
        WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext(), config)
    }
    override fun after() = WorkManagerTestInitHelper.closeWorkDatabase()
}
