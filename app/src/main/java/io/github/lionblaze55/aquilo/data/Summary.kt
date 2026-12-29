/*
 * Human sentences for the cards ("Rain starting in about 20 min", "High of 50° today...") and
 * time/date labels in the location's own time zone.
 */
package io.github.lionblaze55.aquilo.data

import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Generates the short natural-language forecast lines shown on cards and notifications. */
object Summary {

    /** Hour label for the hourly strip ("3 PM" or "15"), in the place's time zone. */
    fun hourLabel(b: WeatherBundle, epoch: Long, is24h: Boolean): String {
        val pattern = if (is24h) "HH:mm" else "h a"
        return DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(Instant.ofEpochSecond(epoch).atZone(b.zone))
    }

    /** Clock time in the place's time zone ("6:42 PM" or "18:42"). */
    fun timeLabel(b: WeatherBundle, epoch: Long, is24h: Boolean): String {
        val pattern = if (is24h) "HH:mm" else "h:mm a"
        return DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(Instant.ofEpochSecond(epoch).atZone(b.zone))
    }

    /** "Rain starting in about 20 min" style nowcast from the 15-minute data, or null. */
    fun nowcast(b: WeatherBundle): String? {
        val now = Clock.nowSec()
        val upcoming = b.minutely.filter { it.time >= now - 900 }.take(9)
        if (upcoming.size < 3) return null
        val wetNow = upcoming.first().precip >= 0.1
        val code = b.current.code
        val word = when {
            Conditions.isMixed(code) -> "Rain and snow"
            Conditions.isFreezing(code) -> "Freezing rain"
            Conditions.isSnow(code) -> "Snow"
            // It's dry now, so the temperature has to tell what it's going to be.
            !Conditions.isPrecip(code) && b.current.temp < 0.5 -> "Snow"
            else -> "Rain"
        }
        if (!wetNow) {
            val start = upcoming.drop(1).firstOrNull { it.precip >= 0.1 } ?: return null
            val mins = ((start.time - now) / 60).coerceAtLeast(5)
            return "$word starting in about ${roundMin(mins)} min."
        }
        val stop = upcoming.drop(1).firstOrNull { it.precip < 0.05 }
        return if (stop != null) "$word stopping in about ${roundMin(((stop.time - now) / 60).coerceAtLeast(5))} min."
        else "$word continuing for the next 2 hours."
    }

    /** Minutes rounded up to the next 5, for friendlier "in about 20 min" wording. */
    private fun roundMin(m: Long) = ((m + 4) / 5 * 5)

    /**
     * The one-line summary under the hourly card title: rain starting or stopping soon from the
     * nowcast, otherwise what the next hours hold.
     */
    fun headline(b: WeatherBundle, f: Fmt, is24h: Boolean): String {
        val parts = mutableListOf<String>()
        nowcast(b)?.let { parts += it }
        val idx = b.nowHourIndex
        val next = b.hourly.drop(idx + 1).take(12)
        if (parts.isEmpty()) {
            val wet = next.firstOrNull { it.precipProb >= 50 && Conditions.isPrecip(it.code) }
            val curPrecip = Conditions.isPrecip(b.current.code)
            when {
                wet != null && !curPrecip -> {
                    val what = Conditions.describe(wet.code).lowercase()
                    parts += "${what.replaceFirstChar { it.uppercase() }} likely around ${hourLabel(b, wet.time, is24h)}."
                }
                curPrecip && next.take(3).all { !Conditions.isPrecip(it.code) } ->
                    parts += "${Conditions.describe(b.current.code, b.current.isDay)} ending soon."
                else -> {
                    val code = Conditions.representative(next.take(8).map { it.code })
                    val same = code == b.current.code || Conditions.sky(code) == Conditions.sky(b.current.code)
                    val what = Conditions.describe(code, if (same) b.current.isDay else next.firstOrNull()?.isDay ?: true) +
                        if (Conditions.isPrecip(code)) "" else " conditions"
                    val trend = if (same) "$what will continue" else "$what expected"
                    parts += "$trend for the next few hours."
                }
            }
        }
        // Temperature: only what's still ahead. The high is mentioned while it's still to come;
        // once the day has peaked (or it's evening), tonight's low instead.
        val ahead = b.todayAhead()
        val yesterday = b.yesterdayDaily
        if (ahead != null) {
            val warmingStill = !ahead.dayOver && ahead.tMax >= b.current.temp + 1.0
            if (warmingStill) {
                var s = "High of ${f.temp(ahead.tMax)} later today"
                if (yesterday != null) {
                    val diff = f.tempValue(ahead.tMax) - f.tempValue(yesterday.tMax)
                    s += when {
                        diff >= 2 -> ", ${diff}° warmer than yesterday"
                        diff <= -2 -> ", ${abs(diff)}° cooler than yesterday"
                        else -> ", similar to yesterday"
                    }
                }
                parts += "$s."
            } else b.tonightLow()?.let { low ->
                parts += if (low <= b.current.temp - 1.0) "Falling to ${f.temp(low)} tonight." else "Staying around ${f.temp(b.current.temp)} tonight."
            }
        }
        val gust = next.take(12).maxOfOrNull { it.windGust } ?: 0.0
        if (gust >= 45) parts += "Wind gusts up to ${f.wind(gust)}."
        return parts.take(2).joinToString(" ")
    }

    /**
     * The rest of today in one sentence: what's still to come, its high and low, and the chance
     * of rain or snow if it's 20% or more. Weather that has already happened today is left out.
     */
    fun dailyLine(b: WeatherBundle, f: Fmt): String {
        val d = b.todayAhead() ?: return Conditions.describe(b.current.code, b.current.isDay)
        val chance = if (d.precipProbMax >= 20) " · ${d.precipProbMax}% chance of precipitation" else ""
        return if (d.dayOver) "Tonight: ${Conditions.describe(d.nightCode, false).lowercase()}. Low ${f.temp(b.tonightLow() ?: d.tMin)}$chance."
        else "${Conditions.describe(d.allDayCode)}. High ${f.temp(d.tMax)}, low ${f.temp(d.tMin)}$chance."
    }

    /** UV index level name (Low … Extreme). */
    fun uvLevel(uv: Double): String = when (uv.roundToInt()) {
        in 0..2 -> "Low"; in 3..5 -> "Moderate"; in 6..7 -> "High"; in 8..10 -> "Very high"; else -> "Extreme"
    }

    /** What to do about the current UV level. */
    fun uvAdvice(uv: Double): String = when (uv.roundToInt()) {
        in 0..2 -> "No protection needed."
        in 3..5 -> "Wear sunscreen if outside for long."
        in 6..7 -> "Sunscreen and a hat recommended."
        else -> "Avoid the midday sun."
    }

    /** Plain-language visibility ("Clear view.", "Slightly hazy.", "Fog is limiting visibility."). */
    fun visibilityText(m: Double): String = when {
        m.isNaN() -> ""
        m >= 20000 -> "Perfectly clear view."
        m >= 10000 -> "Clear view."
        m >= 4000 -> "Slightly hazy."
        m >= 1000 -> "Haze is reducing visibility."
        else -> "Fog is limiting visibility."
    }

    /** Why the feels-like temperature differs from the real one (wind, humidity), or that it doesn't. */
    fun feelsText(c: CurrentWeather): String {
        val d = c.feelsLike - c.temp
        return when {
            d <= -2 && c.windSpeed > 10 -> "Wind is making it feel colder."
            d <= -2 -> "Feels colder than the actual temperature."
            d >= 2 && c.humidity > 55 -> "Humidity is making it feel warmer."
            d >= 2 -> "Feels warmer than the actual temperature."
            else -> "Similar to the actual temperature."
        }
    }

    /** Text for the humidity card. */
    fun humidityText(c: CurrentWeather, f: Fmt) = "The dew point is ${f.temp(c.dewPoint)} right now."

    /** Category name and level (0–5) for an AQI value on the chosen scale. */
    fun aqiCategory(v: Int, scale: AqiScale): Pair<String, Int> = if (scale == AqiScale.US) when {
        v <= 50 -> "Good" to 0
        v <= 100 -> "Moderate" to 1
        v <= 150 -> "Unhealthy for sensitive groups" to 2
        v <= 200 -> "Unhealthy" to 3
        v <= 300 -> "Very unhealthy" to 4
        else -> "Hazardous" to 5
    } else when {
        v <= 20 -> "Good" to 0
        v <= 40 -> "Fair" to 1
        v <= 60 -> "Moderate" to 2
        v <= 80 -> "Poor" to 3
        v <= 100 -> "Very poor" to 4
        else -> "Extremely poor" to 5
    }

    /** Health advice for an AQI level. */
    fun aqiAdvice(level: Int) = when (level) {
        0 -> "Air quality is ideal for outdoor activities."
        1 -> "Unusually sensitive people should limit prolonged exertion outdoors."
        2 -> "Sensitive groups should reduce outdoor activity."
        3 -> "Everyone should limit prolonged outdoor exertion."
        4 -> "Avoid outdoor activity where possible."
        else -> "Stay indoors and keep windows closed."
    }

    /** Level name and number (0–3) for a pollen count of a given type. */
    fun pollenLevel(type: String, v: Double): Pair<String, Int> {
        val (low, high) = when (type) {
            "Grass" -> 20.0 to 200.0
            "Mugwort", "Ragweed" -> 10.0 to 50.0
            else -> 15.0 to 90.0
        }
        return when {
            v < 1 -> "None" to 0
            v < low -> "Low" to 1
            v < high -> "Moderate" to 2
            else -> "High" to 3
        }
    }
}
