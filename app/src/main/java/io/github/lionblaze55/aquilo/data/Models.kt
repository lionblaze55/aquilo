/*
 * Plain data classes for places and weather (current, hourly, daily, air quality, alerts) plus
 * small helpers such as "which hour is now" and "is it night here".
 */
package io.github.lionblaze55.aquilo.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** A saved place (or the device's current location when [isCurrent]). */
data class Place(
    val id: String,
    val name: String,
    val region: String,
    val country: String,
    val countryCode: String,
    val lat: Double,
    val lon: Double,
    val isCurrent: Boolean = false,
) {
    val subtitle: String
        get() = listOf(region, country).filter { it.isNotBlank() && it != name }.distinct().joinToString(", ")

    companion object {
        const val CURRENT_ID = "current"
    }
}

/** Conditions right now, as reported by the forecast model. Metric units throughout. */
data class CurrentWeather(
    val time: Long,
    val temp: Double,
    val feelsLike: Double,
    val humidity: Int,
    val dewPoint: Double,
    val isDay: Boolean,
    val code: Int,
    val cloudCover: Int,
    val pressure: Double,
    val windSpeed: Double,
    val windDir: Int,
    val windGust: Double,
    val visibility: Double,
    val precipitation: Double,
    val uv: Double,
)

/** One hour of the forecast. [time] is the start of the hour in epoch seconds. */
data class HourlyPoint(
    val time: Long,
    val temp: Double,
    val feelsLike: Double,
    val humidity: Int,
    val dewPoint: Double,
    val precipProb: Int,
    val precip: Double,
    val snowfall: Double,
    val code: Int,
    val cloudCover: Int,
    val visibility: Double,
    val windSpeed: Double,
    val windDir: Int,
    val windGust: Double,
    val uv: Double,
    val isDay: Boolean,
    val pressure: Double,
)

/** One day of the forecast, in the place's own time zone. */
data class DailyPoint(
    val date: LocalDate,
    val code: Int,
    val nightCode: Int,
    val tMax: Double,
    val tMin: Double,
    val feelsMax: Double,
    val feelsMin: Double,
    val sunrise: Long,
    val sunset: Long,
    val daylightSec: Double,
    val uvMax: Double,
    val precipSum: Double,
    val snowSum: Double,
    val precipProbMax: Int,
    val windMax: Double,
    val gustMax: Double,
    val windDir: Int,
    val sunshineSec: Double = Double.NaN,
    /** Only for today's "rest of the day" view ([WeatherBundle.todayAhead]): daylight is over, so
     *  only tonight is left and the day's icon and high no longer apply. */
    val dayOver: Boolean = false,
    /** The whole day from midnight to midnight, for places with room for one icon. [code] is only the daytime. */
    val allDayCode: Int = code,
) {
    /**
     * Null on a normal day. Near the poles, a sentence saying the sun stays up or down all day.
     * The forecast then gives midnight for both times, which must not be shown as a sunrise.
     */
    val noSunTimes: String?
        get() = when {
            daylightSec >= 86_340 -> "The sun doesn't set today."
            sunrise <= 0L || sunset <= sunrise -> "The sun doesn't rise today."
            else -> null
        }
}

/** Precipitation for one 15-minute step of the nowcast: [precip] mm in the 15 minutes before [time]. */
data class MinutelyPoint(val time: Long, val precip: Double)

/** Air quality and pollen for a place: current index and pollutants plus hourly pollen counts. */
data class AirQuality(
    val usAqi: Int?,
    val euAqi: Int?,
    val pm25: Double?,
    val pm10: Double?,
    val ozone: Double?,
    val no2: Double?,
    val so2: Double?,
    val co: Double?,
    val pollen: Map<String, Double>,
    val hourlyUs: List<Pair<Long, Int>>,
    val hourlyEu: List<Pair<Long, Int>>,
)

/** A weather alert from the US National Weather Service. */
data class WeatherAlert(
    val id: String,
    val event: String,
    val headline: String,
    val severity: String,
    val description: String,
    val instruction: String,
    val sender: String,
    val effective: Long,
    val expires: Long,
)

/**
 * Everything Aquilo knows about one place's weather, from one fetch. Cached to disk as the raw
 * responses (see WeatherRepository) and rebuilt from them.
 */
data class WeatherBundle(
    val place: Place,
    val fetchedAt: Long,
    val timezone: String,
    val utcOffsetSec: Int,
    val model: String,
    val current: CurrentWeather,
    val hourly: List<HourlyPoint>,
    val daily: List<DailyPoint>,
    val minutely: List<MinutelyPoint>,
    val air: AirQuality?,
    val alerts: List<WeatherAlert>,
) {
    val zone: ZoneId by lazy {
        runCatching { ZoneId.of(timezone) }.getOrElse { ZoneOffset.ofTotalSeconds(utcOffsetSec) }
    }

    /** The calendar date of [epochSec] in this place's time zone. */
    fun localDate(epochSec: Long): LocalDate = Instant.ofEpochSecond(epochSec).atZone(zone).toLocalDate()

    val today: LocalDate get() = Clock.instant().atZone(zone).toLocalDate()

    /** Index into [daily] of today's entry (data includes yesterday). */
    val todayIndex: Int
        get() = daily.indexOfFirst { it.date == today }.let { if (it < 0) 0 else it }

    val todayDaily: DailyPoint? get() = daily.getOrNull(todayIndex)
    val yesterdayDaily: DailyPoint? get() = daily.getOrNull(todayIndex - 1)

    /**
     * How hard it's raining or snowing right now, in mm per hour (water equivalent): the latest
     * 15-minute nowcast if there is one, otherwise this hour's forecast. Drives how many drops or
     * flakes the sky shows.
     */
    fun precipRateNow(nowSec: Long = Clock.nowSec()): Double {
        minutely.lastOrNull { it.time <= nowSec && it.time > nowSec - 1800 }?.let { return it.precip * 4.0 }
        return hourly.lastOrNull { it.time <= nowSec }?.precip ?: current.precipitation
    }

    /**
     * Today, counting only what's still to come: the high, low, conditions, chance of rain or snow
     * and wind from now until midnight, built from the hourly forecast and the current conditions.
     * Anything earlier today (a morning low, a shower that has passed, a midday high when it's
     * now cooling off) is left out, so a summary or forecast never describes weather that has
     * already happened. Fixed facts like sunrise and sunset are kept. Null with no daily data.
     * Used by the summaries, the UV tile and today's chance of rain; the displayed high and low
     * stay the full day's, as in most phone weather apps.
     */
    fun todayAhead(nowSec: Long = Clock.nowSec()): DailyPoint? {
        val d = todayDaily ?: return null
        val midnight = d.date.plusDays(1).atStartOfDay(zone).toEpochSecond()
        // Temperatures and conditions are instantaneous: from the current hour on. Precipitation
        // in an hourly entry is the total for the hour before it, so those start after now.
        val from = hourly.lastOrNull { it.time <= nowSec }?.time ?: nowSec
        val rest = hourly.filter { it.time in from until midnight }
        val wet = hourly.filter { it.time > nowSec && it.time <= midnight }
        val c = current
        val dayHours = rest.filter { it.isDay }
        val nightHours = rest.filter { !it.isDay }
        val dayOver = dayHours.isEmpty() && (!c.isDay || nowSec > d.sunset)
        val temps = rest.map { it.temp } + c.temp
        val feels = rest.map { it.feelsLike } + c.feelsLike
        return d.copy(
            // Daytime weather still to come: now, plus the rest of today's daylight hours.
            code = if (dayOver) d.code else Conditions.representative(listOf(c.code) + dayHours.filter { it.time > from }.map { it.code }),
            allDayCode = Conditions.representative(rest.map { it.code }.ifEmpty { listOf(c.code) }),
            nightCode = if (nightHours.isEmpty()) d.nightCode else Conditions.representative(nightHours.map { it.code }),
            tMax = temps.max(), tMin = temps.min(),
            feelsMax = feels.max(), feelsMin = feels.min(),
            uvMax = (rest.map { it.uv }.filter { !it.isNaN() } + c.uv).max(),
            precipSum = wet.sumOf { it.precip },
            snowSum = wet.sumOf { it.snowfall },
            precipProbMax = wet.maxOfOrNull { it.precipProb } ?: 0,
            windMax = (rest.map { it.windSpeed } + c.windSpeed).max(),
            gustMax = (rest.map { it.windGust } + c.windGust).max(),
            dayOver = dayOver,
        )
    }

    /**
     * The hours of [d]'s night, from 6 PM to 6 AM the next morning. These are the hours its night icon is for
     * (see OpenMeteo.kt), so numbers next to that icon have to come from them too.
     */
    fun nightHours(d: DailyPoint): List<HourlyPoint> {
        val evening = d.date.atTime(18, 0).atZone(zone).toEpochSecond()
        return hourly.filter { it.time >= evening && it.time < evening + 12 * 3600 }
    }

    /** Tonight's lowest temperature: from now until 9 AM tomorrow. Null without hourly data. */
    fun tonightLow(nowSec: Long = Clock.nowSec()): Double? {
        val d = todayDaily ?: return null
        val until = d.date.plusDays(1).atTime(9, 0).atZone(zone).toEpochSecond()
        return (hourly.filter { it.time in nowSec..until }.map { it.temp } + current.temp).min()
    }

    /**
     * Daily entries starting from today. Like most phone weather apps, today keeps the whole
     * day's high, low and icons; only its chance of rain or snow counts just the hours still ahead.
     */
    val forecastDays: List<DailyPoint>
        get() = daily.drop(todayIndex).let { days ->
            val ahead = todayAhead() ?: return@let days
            listOf(days.first().copy(precipProbMax = ahead.precipProbMax)) + days.drop(1)
        }

    /** Index of the hourly slot containing "now". */
    val nowHourIndex: Int
        get() {
            val now = Clock.nowSec()
            val i = hourly.indexOfLast { it.time <= now }
            return if (i < 0) 0 else i
        }

    /**
     * Conditions for right now, kept fresh between downloads. While the last download is under
     * 45 minutes old this is [current] as reported. After that it's taken from the hourly forecast
     * for this hour, with the temperature eased towards the next hour's. Widgets and the
     * status-bar notification use it, so they keep moving through the day even when the phone
     * holds back background downloads.
     */
    fun currentNow(nowSec: Long = Clock.nowSec()): CurrentWeather {
        if (nowSec - fetchedAt / 1000 < 45 * 60) return current
        val i = hourly.indexOfLast { it.time <= nowSec }
        if (i < 0) return current
        val h = hourly[i]
        val next = hourly.getOrNull(i + 1) ?: h
        val k = ((nowSec - h.time) / 3600.0).coerceIn(0.0, 1.0)
        /** Part way from [a] to [b], by how far through the hour we are. */
        fun mix(a: Double, b: Double) = a + (b - a) * k
        return current.copy(
            time = nowSec, temp = mix(h.temp, next.temp), feelsLike = mix(h.feelsLike, next.feelsLike),
            humidity = h.humidity, dewPoint = h.dewPoint, isDay = h.isDay, code = h.code, cloudCover = h.cloudCover,
            pressure = h.pressure, windSpeed = h.windSpeed, windDir = h.windDir, windGust = h.windGust,
            visibility = h.visibility, precipitation = h.precip, uv = h.uv,
        )
    }

    val isNightNow: Boolean
        get() {
            val now = Clock.nowSec()
            val d = todayDaily ?: return !current.isDay
            // Polar day/night: no sunrise or sunset that day.
            if (d.sunrise <= 0L || d.sunset <= 0L || d.sunset <= d.sunrise) return !current.isDay
            return now < d.sunrise || now > d.sunset
        }
}
