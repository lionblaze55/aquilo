/*
 * Checks that a refresh shows the forecast as soon as it arrives. Slow alerts, air quality or
 * visibility, and a phone that can't find its location, must not hold it up.
 */
package io.github.lionblaze55.aquilo

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import io.github.lionblaze55.aquilo.data.services.Http
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.SettingsStore
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.WeatherRepository
import io.github.lionblaze55.aquilo.ui.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** How long a refresh keeps you waiting. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RefreshSpeedTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val columbus = Place("om_1", "Columbus", "Ohio", "United States", "US", 39.96, -83.0)
    /** When each service was asked, in milliseconds since the test began. */
    private val asked = ConcurrentHashMap<String, Long>()

    /** Puts the real network back. */
    @After fun tearDown() { Http.fakeNet = null }

    /** A forecast response with every field the app asked for in [url]. */
    private fun forecast(url: String, visibility: Boolean): String {
        val start = java.time.LocalDate.now(java.time.ZoneId.of("America/New_York")).minusDays(1).atStartOfDay(java.time.ZoneId.of("America/New_York")).toEpochSecond()
        /** The names listed after [key] in the address. */
        fun names(key: String) = url.substringAfter("&$key=").substringBefore("&").split(",")
        /** Values for [n] steps of [step] seconds. */
        fun block(key: String, n: Int, step: Long) = JSONObject().put("time", JSONArray((0 until n).map { start + it * step })).also { o ->
            names(key).forEach { name -> o.put(name, JSONArray((0 until n).map { i ->
                when { name == "visibility" && !visibility -> JSONObject.NULL; name == "sunrise" -> start + i * 86400 + 28000; name == "sunset" -> start + i * 86400 + 61000; else -> 10 } })) }
        }
        val cur = JSONObject().put("time", System.currentTimeMillis() / 1000)
        names("current").forEach { cur.put(it, if (it == "visibility" && !visibility) JSONObject.NULL else 10) }
        return JSONObject().put("timezone", "America/New_York").put("utc_offset_seconds", -18000).put("current", cur)
            .put("hourly", block("hourly", 360, 3600)).apply { if ("&daily=" in url) put("daily", block("daily", 15, 86400)) }.toString()
    }

    /** A network where each service takes the given time. A negative time fails after that long. */
    private fun network(forecastMs: Long, airMs: Long, alertsMs: Long, visibilityMs: Long = 0, hasVisibility: Boolean = true) {
        val began = System.currentTimeMillis()
        Http.fakeNet = { url ->
            val name = when { "air-quality" in url -> "air"; "weather.gov" in url -> "alerts"; "gfs_seamless" in url -> "visibility"; else -> "forecast" }
            asked[name] = System.currentTimeMillis() - began
            val ms = when (name) { "air" -> airMs; "alerts" -> alertsMs; "visibility" -> visibilityMs; else -> forecastMs }
            delay(kotlin.math.abs(ms))
            if (ms < 0) throw IOException("failed")
            when (name) {
                "air" -> """{"current":{"us_aqi":42}}"""
                "alerts" -> """{"features":[]}"""
                "visibility" -> forecast(url, true)
                else -> forecast(url, hasVisibility)
            }
        }
    }

    /** The forecast is handed over at once and the slow services are added after. */
    @Test fun slowAlertsDontHoldUpTheForecast() = runBlocking {
        network(forecastMs = 100, airMs = 900, alertsMs = 2500)
        val began = System.currentTimeMillis(); var early: WeatherBundle? = null; var at = 0L
        val done = WeatherRepository(ctx, SettingsStore(ctx)).refresh(columbus, true) { early = it; at = System.currentTimeMillis() - began }.getOrThrow()
        assertNotNull(early); assertTrue("shown after $at ms", at < 900)
        assertTrue(System.currentTimeMillis() - began >= 2500)
        assertEquals(42, done.air?.usAqi)
    }

    /** With no connection to the forecast the error shows without waiting for the others. */
    @Test fun failureIsQuick() = runBlocking {
        network(forecastMs = -100, airMs = 5000, alertsMs = 5000)
        val began = System.currentTimeMillis()
        assertTrue(WeatherRepository(ctx, SettingsStore(ctx)).refresh(columbus, true).isFailure)
        assertTrue(System.currentTimeMillis() - began < 2500)
    }

    /** Missing visibility is fetched after the forecast the first time and alongside it from then on. */
    @Test fun visibilityIsAskedForAlongside() = runBlocking {
        val repo = WeatherRepository(ctx, SettingsStore(ctx))
        network(forecastMs = 600, airMs = 10, alertsMs = 10, visibilityMs = 400, hasVisibility = false)
        var early: WeatherBundle? = null
        assertEquals(10.0, repo.refresh(columbus, true).getOrThrow().current.visibility, 0.0)
        assertTrue("first time after", asked["visibility"]!! >= 600)
        Thread.sleep(2100)
        network(forecastMs = 600, airMs = 10, alertsMs = 10, visibilityMs = 1200, hasVisibility = false)
        repo.refresh(columbus, true) { early = it }.getOrThrow()
        assertTrue("then alongside", asked["visibility"]!! < 500)
        assertEquals("the early forecast keeps the last visibility", 10.0, early!!.current.visibility, 0.0)
    }

    /** The whole app: the phone never finds its location, yet the weather shows and the spinner stops. */
    @Test fun locationDoesntHoldUpTheWeather() {
        val app = AquiloApp()
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java).apply { isAccessible = true }.invoke(app, ctx)
        AquiloApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        shadowOf(ctx).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        val lm = ctx.getSystemService(android.location.LocationManager::class.java)
        shadowOf(lm).setProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER, true)
        AquiloApp.settings.update { it.copy(useCurrentLocation = true, onboarded = true) }
        AquiloApp.places.setCurrent(columbus.copy(id = Place.CURRENT_ID, isCurrent = true))
        network(forecastMs = 200, airMs = 300, alertsMs = 4000)
        val vm = MainViewModel(ctx)
        val began = System.currentTimeMillis()
        vm.refreshAll(true)
        assertTrue("spinner starts", Place.CURRENT_ID in vm.refreshing.value)
        while (vm.weather.value.isEmpty() || vm.refreshing.value.isNotEmpty()) {
            assertTrue("still waiting", System.currentTimeMillis() - began < 3500)
            Thread.sleep(20); shadowOf(android.os.Looper.getMainLooper()).idle()
        }
        assertTrue("still looking for the location", vm.locating.value)
    }
}
