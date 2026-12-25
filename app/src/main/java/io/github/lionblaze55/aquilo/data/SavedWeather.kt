/*
 * What's saved on disk for each place: the answers from the weather services exactly as they came
 * in. They're read again each time, so a new version of the app can use more of what was saved.
 */
package io.github.lionblaze55.aquilo.data

import io.github.lionblaze55.aquilo.data.services.AirQualityService
import io.github.lionblaze55.aquilo.data.services.OpenMeteo
import io.github.lionblaze55.aquilo.data.services.WeatherAlerts
import org.json.JSONObject

/** An answer from a service and when it was downloaded. */
internal class SavedAnswer(val json: JSONObject, val at: Long) {
    /** This answer, or null once it's older than [maxAge]. */
    fun ifNewerThan(maxAge: Long, now: Long): SavedAnswer? = takeIf { now - at <= maxAge }
}

/** All the answers for one place. */
internal class SavedWeather(val fetchedAt: Long, val forecast: JSONObject, val air: SavedAnswer?, val alerts: SavedAnswer?) {
    /** The model whose missing visibility was filled in from another one, or "". */
    val visibilityFilledFor: String get() = forecast.optString(VISIBILITY_FILLED)

    /** Reads the answers. Broken air quality or alerts are left out, a broken forecast throws. */
    fun toBundle(place: Place): WeatherBundle = OpenMeteo.read(
        place, fetchedAt, forecast,
        air = air?.let { runCatching { AirQualityService.read(it.json) }.getOrNull() },
        alerts = alerts?.let { runCatching { WeatherAlerts.read(it.json) }.getOrNull() }.orEmpty(),
    )

    /** For saving. The coordinates tell whether "current location" has moved since. */
    fun toJson(place: Place): JSONObject = JSONObject()
        .put("fetchedAt", fetchedAt).put("lat", place.lat).put("lon", place.lon).put("forecast", forecast)
        .put("air", air?.json).put("airAt", air?.at)
        .put("alerts", alerts?.json).put("alertsAt", alerts?.at)

    companion object {
        /** Marks a forecast whose visibility came from another model. */
        const val VISIBILITY_FILLED = "_visibilityFor"

        /** Reads what [toJson] wrote. */
        fun fromJson(o: JSONObject): SavedWeather {
            val fetchedAt = o.getLong("fetchedAt")
            /** One of the smaller answers with its own download time. */
            fun answer(key: String) = o.optJSONObject(key)?.let { SavedAnswer(it, o.optLong("${key}At", fetchedAt)) }
            return SavedWeather(fetchedAt, o.getJSONObject("forecast"), answer("air"), answer("alerts"))
        }
    }
}
