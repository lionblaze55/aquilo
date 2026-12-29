/*
 * Sends the forecast to smartwatches through Gadgetbridge's generic weather broadcast
 * (the same WeatherSpec format other weather apps use).
 */
package io.github.lionblaze55.aquilo.work

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import io.github.lionblaze55.aquilo.AquiloApp
import io.github.lionblaze55.aquilo.data.AirQuality
import io.github.lionblaze55.aquilo.data.Astronomy
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.DailyPoint
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.allPlaces
import io.github.lionblaze55.aquilo.data.attempt
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sends weather to Gadgetbridge (smartwatches / bands) using its generic weather intent,
 * the documented interoperability mechanism. The payload is a WeatherSpec v4:
 * temperatures in Kelvin, wind in km/h, OpenWeatherMap condition codes.
 */
object Gadgetbridge {
    const val ACTION = "nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER"
    val PACKAGES = listOf(
        "nodomain.freeyourgadget.gadgetbridge",
        "nodomain.freeyourgadget.gadgetbridge.nightly",
        "nodomain.freeyourgadget.gadgetbridge.nightly_nopebble",
        "com.espruino.gadgetbridge.banglejs",
        "com.espruino.gadgetbridge.banglejs.nightly",
    )

    /** Which Gadgetbridge builds (stable, nightly) are installed. */
    fun installed(ctx: Context): List<String> = PACKAGES.filter {
        runCatching { ctx.packageManager.getPackageInfo(it, 0); true }.getOrElse { e -> e !is PackageManager.NameNotFoundException && false }
    }

    /** Broadcasts all locations (first = primary). Returns the number of Gadgetbridge apps reached. */
    fun send(ctx: Context, force: Boolean = false): Int {
        if (!force && !AquiloApp.settings.value.gadgetbridge) return 0
        val targets = installed(ctx)
        if (targets.isEmpty()) return 0
        val bundles = allPlaces().mapNotNull { AquiloApp.repo.cached(it) }
        if (bundles.isEmpty()) return 0
        val specs = bundles.mapIndexed { i, b -> spec(b, withHourly = i == 0) }
        val secondary = JSONArray().also { a -> specs.drop(1).forEach { a.put(it) } }
        val all = JSONArray().also { a -> specs.forEach { a.put(it) } }
        val gz = ByteArrayOutputStream().also { bos -> GZIPOutputStream(bos).use { it.write(all.toString().toByteArray(Charsets.UTF_8)) } }.toByteArray()
        targets.forEach { pkg ->
            val intent = Intent(ACTION).setPackage(pkg)
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                .putExtra("WeatherJson", specs.first().toString())     // legacy receivers
                .putExtra("WeatherSecondaryJson", secondary.toString())
                .putExtra("WeatherGz", gz)                             // current receivers
            attempt("send weather to a watch") { ctx.sendBroadcast(intent) }
        }
        return targets.size
    }

    /** Kelvin, rounded, as Gadgetbridge expects temperatures. */
    private fun k(c: Double) = (c + 273.15).roundToInt()

    /** WMO weather code → OpenWeatherMap condition code. */
    fun owmCode(wmo: Int): Int = when (wmo) {
        0 -> 800; 1 -> 801; 2 -> 802; 3 -> 804
        45, 48 -> 741
        51 -> 300; 53 -> 301; 55 -> 302
        56, 57 -> 511
        61 -> 500; 63 -> 501; 65 -> 502
        66, 67 -> 511
        Conditions.RAIN_SOME_SNOW, Conditions.SNOW_SOME_RAIN -> 616
        71 -> 600; 73 -> 601; 75 -> 602; 77 -> 600
        80 -> 520; 81 -> 521; 82 -> 522
        85 -> 620; 86 -> 622
        95 -> 211; 96, 99 -> 202
        else -> 804
    }

    /** The weather in Gadgetbridge's format, with hourly data if [withHourly]. */
    internal fun spec(b: WeatherBundle, withHourly: Boolean): JSONObject {
        val c = b.current
        val today = b.todayDaily
        val now = Clock.nowSec()
        val o = JSONObject()
            .put("timestamp", (b.fetchedAt / 1000).toInt())
            .put("location", b.place.name)
            .put("currentTemp", k(c.temp))
            .put("currentConditionCode", owmCode(c.code))
            .put("currentCondition", Conditions.describe(c.code, !b.isNightNow))
            .put("currentHumidity", c.humidity)
            .put("todayMaxTemp", k(today?.tMax ?: c.temp))
            .put("todayMinTemp", k(today?.tMin ?: c.temp))
            .put("windSpeed", c.windSpeed)
            .put("windDirection", c.windDir)
            .put("uvIndex", c.uv)
            .put("precipProbability", b.hourly.getOrNull(b.nowHourIndex)?.precipProb?.coerceAtLeast(0) ?: 0)
            .put("dewPoint", k(c.dewPoint))
            .put("pressure", c.pressure)
            .put("cloudCover", c.cloudCover)
            .put("feelsLikeTemp", k(c.feelsLike))
            .put("latitude", b.place.lat)
            .put("longitude", b.place.lon)
            .put("isCurrentLocation", if (b.place.isCurrent) 1 else 0)
        if (!c.visibility.isNaN()) o.put("visibility", c.visibility)
        if (today != null) {
            o.put("sunRise", today.sunrise.toInt()).put("sunSet", today.sunset.toInt())
            val dayStart = today.date.atStartOfDay(b.zone).toEpochSecond()
            val (rise, set) = Astronomy.moonTimes(dayStart, b.place.lat, b.place.lon)
            rise?.let { o.put("moonRise", it.toInt()) }
            set?.let { o.put("moonSet", it.toInt()) }
            o.put("moonPhase", (Astronomy.moonIllumination(Clock.nowMs()).phase * 360).toInt() % 360)
        }
        b.air?.let { o.put("airQuality", airQuality(it)) }
        // Daily forecasts start from tomorrow, per the WeatherSpec contract.
        o.put("forecasts", JSONArray(b.forecastDays.drop(1).take(10).map { daily(b, it) }))
        if (withHourly) o.put("hourly", JSONArray(b.hourly.filter { it.time >= now - 3600 }.take(24).map { hourly(it) }))
        return o
    }

    /** One day of the forecast. */
    private fun daily(b: WeatherBundle, d: DailyPoint): JSONObject {
        val humidity = b.hourly.filter { b.localDate(it.time) == d.date }.map { it.humidity }
        return JSONObject()
            .put("conditionCode", owmCode(d.allDayCode))
            .put("maxTemp", k(d.tMax)).put("minTemp", k(d.tMin))
            .put("humidity", if (humidity.isEmpty()) 0 else humidity.average().roundToInt())
            .put("windSpeed", d.windMax).put("windDirection", d.windDir)
            .put("uvIndex", d.uvMax).put("precipProbability", d.precipProbMax.coerceAtLeast(0))
            .put("sunRise", d.sunrise.toInt()).put("sunSet", d.sunset.toInt())
    }

    /** One hour of the forecast. */
    private fun hourly(h: HourlyPoint) = JSONObject()
        .put("timestamp", h.time.toInt()).put("temp", k(h.temp))
        .put("conditionCode", owmCode(h.code)).put("humidity", h.humidity)
        .put("windSpeed", h.windSpeed).put("windDirection", h.windDir)
        .put("uvIndex", h.uv).put("precipProbability", h.precipProb.coerceAtLeast(0))

    /** The air quality now. -1 means unknown. */
    private fun airQuality(a: AirQuality) = JSONObject()
        .put("aqi", a.usAqi ?: a.euAqi ?: -1)
        .put("co", a.co?.let { it / 1000.0 } ?: -1.0)   // µg/m³ → mg/m³
        .put("no2", a.no2 ?: -1.0).put("o3", a.ozone ?: -1.0)
        .put("pm10", a.pm10 ?: -1.0).put("pm25", a.pm25 ?: -1.0).put("so2", a.so2 ?: -1.0)
        .put("coAqi", -1).put("no2Aqi", -1).put("o3Aqi", -1).put("pm10Aqi", -1).put("pm25Aqi", -1).put("so2Aqi", -1)
}
