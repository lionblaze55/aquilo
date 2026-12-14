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
)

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
 * responses (see Repository) and rebuilt from them.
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

    val today: LocalDate get() = Instant.now().atZone(zone).toLocalDate()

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
    fun precipRateNow(nowSec: Long = System.currentTimeMillis() / 1000): Double {
        minutely.lastOrNull { it.time <= nowSec && it.time > nowSec - 1800 }?.let { return it.precip * 4.0 }
        return hourly.lastOrNull { it.time <= nowSec }?.precip ?: current.precipitation
    }

    /** Daily entries starting from today. */
    val forecastDays: List<DailyPoint> get() = daily.drop(todayIndex)

    /** Index of the hourly slot containing "now". */
    val nowHourIndex: Int
        get() {
            val now = System.currentTimeMillis() / 1000
            val i = hourly.indexOfLast { it.time <= now }
            return if (i < 0) 0 else i
        }

    val isNightNow: Boolean
        get() {
            val now = System.currentTimeMillis() / 1000
            val d = todayDaily ?: return !current.isDay
            // Polar day/night: no sunrise or sunset that day.
            if (d.sunrise <= 0L || d.sunset <= 0L || d.sunset <= d.sunrise) return !current.isDay
            return now < d.sunrise || now > d.sunset
        }
}
