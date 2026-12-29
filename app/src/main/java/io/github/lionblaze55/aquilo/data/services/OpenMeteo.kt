/*
 * The forecast, from Open-Meteo (https://open-meteo.com/en/docs). Free, no key.
 *
 * To add a value from the forecast:
 *   1. add its name to CURRENT, HOURLY or DAILY below (names are in Open-Meteo's docs);
 *   2. add a field to CurrentWeather, HourlyPoint or DailyPoint in data/Models.kt;
 *   3. fill that field in current(), hourly() or daily().
 */
package io.github.lionblaze55.aquilo.data.services

import io.github.lionblaze55.aquilo.data.AirQuality
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.CurrentWeather
import io.github.lionblaze55.aquilo.data.DailyPoint
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.MinutelyPoint
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.WeatherAlert
import io.github.lionblaze55.aquilo.data.WeatherBundle
import java.time.Instant
import java.time.ZoneOffset
import org.json.JSONArray
import org.json.JSONObject

/** Asks for the forecast and reads the answer. */
object OpenMeteo {
    private const val CURRENT = "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,snowfall," +
        "weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,dew_point_2m,visibility,uv_index"
    private const val HOURLY = "temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m," +
        "precipitation_probability,precipitation,snowfall,weather_code,cloud_cover,visibility,wind_speed_10m," +
        "wind_direction_10m,wind_gusts_10m,uv_index,is_day,pressure_msl"
    private const val DAILY = "weather_code,temperature_2m_max,temperature_2m_min,apparent_temperature_max," +
        "apparent_temperature_min,sunrise,sunset,daylight_duration,uv_index_max,precipitation_sum,snowfall_sum," +
        "precipitation_probability_max,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant,sunshine_duration"

    /** The address of a forecast from [model] (one of WEATHER_MODELS): yesterday and the next 14 days. */
    fun url(lat: Double, lon: Double, model: String) =
        "https://api.open-meteo.com/v1/forecast?latitude=${coordinate(lat)}&longitude=${coordinate(lon)}" +
            "&current=$CURRENT&hourly=$HOURLY&daily=$DAILY&minutely_15=precipitation" +
            "&past_minutely_15=4&forecast_minutely_15=12&timezone=auto&timeformat=unixtime" +
            "&past_days=1&forecast_days=14&models=$model"

    /** Reads a forecast and puts it together with the place's [air] quality and [alerts]. */
    fun read(place: Place, fetchedAt: Long, json: JSONObject, air: AirQuality?, alerts: List<WeatherAlert>): WeatherBundle {
        val offset = json.optInt("utc_offset_seconds", 0)
        val hourly = hourly(TimeTable(json.getJSONObject("hourly")))
        return WeatherBundle(
            place = place,
            fetchedAt = fetchedAt,
            timezone = json.optString("timezone", "UTC"),
            utcOffsetSec = offset,
            model = json.optString("_model", "best_match"),
            current = current(json.optJSONObject("current") ?: JSONObject(), hourly),
            hourly = hourly,
            daily = daily(TimeTable(json.getJSONObject("daily")), hourly, offset),
            minutely = json.optJSONObject("minutely_15")?.let { nextMinutes(TimeTable(it)) } ?: emptyList(),
            air = air,
            alerts = alerts,
        )
    }

    /** Hour by hour. Hours without a temperature are left out: the model doesn't reach that far. */
    private fun hourly(t: TimeTable): List<HourlyPoint> = t.times.indices.mapNotNull { i ->
        val temp = t.value("temperature_2m", i)
        if (temp.isNaN()) null else HourlyPoint(
            time = t.times[i],
            temp = temp,
            feelsLike = t.value("apparent_temperature", i, temp),
            humidity = t.value("relative_humidity_2m", i, 0.0).toInt(),
            dewPoint = t.value("dew_point_2m", i, temp),
            precipProb = t.value("precipitation_probability", i, -1.0).toInt(),
            precip = t.value("precipitation", i, 0.0),
            snowfall = t.value("snowfall", i, 0.0),
            code = Conditions.withMix(t.value("weather_code", i, 3.0).toInt(), t.value("precipitation", i, 0.0), t.value("snowfall", i, 0.0)),
            cloudCover = t.value("cloud_cover", i, 0.0).toInt(),
            visibility = t.value("visibility", i),
            windSpeed = t.value("wind_speed_10m", i, 0.0),
            windDir = t.value("wind_direction_10m", i, 0.0).toInt(),
            windGust = t.value("wind_gusts_10m", i, 0.0),
            uv = t.value("uv_index", i, 0.0),
            isDay = t.value("is_day", i, 1.0) > 0.5,
            pressure = t.value("pressure_msl", i),
        )
    }

    /**
     * Day by day. The day's icon comes from the hours between 6 AM and 6 PM and the night's from 6 PM to
     * 6 AM. The forecast has an icon for each day too, but that's for its worst hour. It's only used for
     * days the hours don't reach.
     */
    private fun daily(t: TimeTable, hourly: List<HourlyPoint>, utcOffset: Int): List<DailyPoint> = t.times.indices.mapNotNull { i ->
        val max = t.value("temperature_2m_max", i)
        val min = t.value("temperature_2m_min", i)
        if (max.isNaN() || min.isNaN()) return@mapNotNull null
        val start = t.times[i]
        /** The weather codes between two hours of this day. */
        fun codes(from: Int, to: Int) = hourly.filter { it.time >= start + from * 3600 && it.time < start + to * 3600 }.map { it.code }
        /** One code for the hours between [from] and [to], or [other] if most of them are missing. */
        fun codeFor(from: Int, to: Int, other: Int) = codes(from, to).let { if (it.size * 2 < to - from) other else Conditions.representative(it) }
        val worst = t.value("weather_code", i, 3.0).toInt()
        val code = codeFor(6, 18, worst)
        DailyPoint(
            date = Instant.ofEpochSecond(start + 3600).atOffset(ZoneOffset.ofTotalSeconds(utcOffset)).toLocalDate(),
            code = code,
            nightCode = codeFor(18, 30, code),
            tMax = max,
            tMin = min,
            feelsMax = t.value("apparent_temperature_max", i, max),
            feelsMin = t.value("apparent_temperature_min", i, min),
            sunrise = t.value("sunrise", i, 0.0).toLong(),
            sunset = t.value("sunset", i, 0.0).toLong(),
            daylightSec = t.value("daylight_duration", i, 0.0),
            uvMax = t.value("uv_index_max", i, 0.0),
            precipSum = t.value("precipitation_sum", i, 0.0),
            snowSum = t.value("snowfall_sum", i, 0.0),
            precipProbMax = t.value("precipitation_probability_max", i, -1.0).toInt(),
            windMax = t.value("wind_speed_10m_max", i, 0.0),
            gustMax = t.value("wind_gusts_10m_max", i, 0.0),
            windDir = t.value("wind_direction_10m_dominant", i, 0.0).toInt(),
            sunshineSec = t.value("sunshine_duration", i),
            allDayCode = codeFor(0, 24, worst),
        )
    }

    /** The weather right now. Anything missing is taken from the hour we're in. */
    private fun current(c: JSONObject, hourly: List<HourlyPoint>): CurrentWeather {
        val now = c.optLong("time", Clock.nowSec())
        val hour = hourly.lastOrNull { it.time <= now } ?: hourly.firstOrNull()
        val temp = c.number("temperature_2m").orElse(hour?.temp ?: 0.0)
        return CurrentWeather(
            time = now,
            temp = temp,
            feelsLike = c.number("apparent_temperature").orElse(hour?.feelsLike ?: temp),
            humidity = c.number("relative_humidity_2m").orElse(hour?.humidity?.toDouble() ?: 0.0).toInt(),
            dewPoint = c.number("dew_point_2m").orElse(hour?.dewPoint ?: temp),
            isDay = c.number("is_day").orElse(if (hour?.isDay != false) 1.0 else 0.0) > 0.5,
            code = Conditions.withMix(c.number("weather_code").orElse(hour?.code?.toDouble() ?: 3.0).toInt(),
                c.number("precipitation").orElse(0.0), c.number("snowfall").orElse(0.0)),
            cloudCover = c.number("cloud_cover").orElse(hour?.cloudCover?.toDouble() ?: 0.0).toInt(),
            pressure = c.number("pressure_msl").orElse(hour?.pressure ?: 1013.0).orElse(1013.0),
            windSpeed = c.number("wind_speed_10m").orElse(hour?.windSpeed ?: 0.0),
            windDir = c.number("wind_direction_10m").orElse(hour?.windDir?.toDouble() ?: 0.0).toInt(),
            windGust = c.number("wind_gusts_10m").orElse(hour?.windGust ?: 0.0),
            visibility = c.number("visibility").orElse(hour?.visibility ?: Double.NaN),
            precipitation = c.number("precipitation").orElse(hour?.precip ?: 0.0),
            uv = c.number("uv_index").orElse(hour?.uv ?: 0.0),
        )
    }

    /** Rain in 15-minute steps for the next few hours. */
    private fun nextMinutes(t: TimeTable): List<MinutelyPoint> = t.times.indices.mapNotNull { i ->
        t.value("precipitation", i).takeUnless { it.isNaN() }?.let { MinutelyPoint(t.times[i], it) }
    }
}

/**
 * Visibility from another model. Some forecast models leave visibility out, so it's filled in from
 * NOAA's GFS, which covers the whole world.
 */
object Visibility {
    /** The address of visibility alone, for the same days as [OpenMeteo.url] so the hours line up. */
    fun url(lat: Double, lon: Double) =
        "https://api.open-meteo.com/v1/forecast?latitude=${coordinate(lat)}&longitude=${coordinate(lon)}" +
            "&current=visibility&hourly=visibility&timezone=auto&timeformat=unixtime&past_days=1&forecast_days=14&models=gfs_seamless"

    /** True if a forecast has no visibility at all. */
    fun isMissing(forecast: JSONObject): Boolean {
        val v = forecast.optJSONObject("hourly")?.optJSONArray("visibility") ?: return true
        return (0 until v.length()).all { v.isNull(it) }
    }

    /** Fills the gaps in [forecast]'s visibility from [other], keeping the values it already has. */
    fun fill(forecast: JSONObject, other: JSONObject) {
        val hourly = forecast.optJSONObject("hourly") ?: return
        val from = TimeTable(other.optJSONObject("hourly") ?: return)
        val byTime = from.times.indices.associate { from.times[it] to from.value("visibility", it) }
        val own = TimeTable(hourly)
        val filled = JSONArray()
        own.times.forEachIndexed { i, time ->
            val v = own.value("visibility", i).orElse(byTime[time] ?: Double.NaN)
            filled.put(if (v.isNaN()) JSONObject.NULL else v)
        }
        hourly.put("visibility", filled)
        val now = forecast.optJSONObject("current") ?: return
        val otherNow = other.optJSONObject("current")?.number("visibility") ?: return
        if (now.isNull("visibility") && !otherNow.isNaN()) now.put("visibility", otherNow)
    }
}
