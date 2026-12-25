/*
 * Air quality and pollen, from Open-Meteo (https://open-meteo.com/en/docs/air-quality-api). Pollen
 * is only available in Europe. Free, no key.
 */
package io.github.lionblaze55.aquilo.data.services

import io.github.lionblaze55.aquilo.data.AirQuality
import org.json.JSONObject

/** Asks for air quality and reads the answer. */
object AirQualityService {
    private const val CURRENT = "us_aqi,european_aqi,pm10,pm2_5,carbon_monoxide,nitrogen_dioxide,sulphur_dioxide," +
        "ozone,alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen"

    /** Pollen fields and what they're called in the app. */
    private val POLLEN = linkedMapOf(
        "grass_pollen" to "Grass", "birch_pollen" to "Birch", "alder_pollen" to "Alder",
        "olive_pollen" to "Olive", "mugwort_pollen" to "Mugwort", "ragweed_pollen" to "Ragweed",
    )

    /** The address of the current values and the next 4 days of air quality index. */
    fun url(lat: Double, lon: Double) =
        "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${coordinate(lat)}&longitude=${coordinate(lon)}" +
            "&current=$CURRENT&hourly=us_aqi,european_aqi&timezone=auto&timeformat=unixtime&forecast_days=4"

    /** Reads an answer, or null if it has no current values. */
    fun read(json: JSONObject): AirQuality? {
        val now = json.optJSONObject("current") ?: return null
        /** A current value, or null when it's missing. */
        fun value(key: String) = now.number(key).takeUnless { it.isNaN() }
        val hourly = json.optJSONObject("hourly")?.takeIf { it.has("time") }?.let { TimeTable(it) }
        /** An hourly index as (time, value) pairs, without the gaps. */
        fun index(key: String): List<Pair<Long, Int>> = hourly?.times.orEmpty().mapIndexedNotNull { i, time ->
            hourly!!.value(key, i).takeUnless { it.isNaN() }?.let { time to it.toInt() }
        }
        return AirQuality(
            usAqi = value("us_aqi")?.toInt(),
            euAqi = value("european_aqi")?.toInt(),
            pm25 = value("pm2_5"),
            pm10 = value("pm10"),
            ozone = value("ozone"),
            no2 = value("nitrogen_dioxide"),
            so2 = value("sulphur_dioxide"),
            co = value("carbon_monoxide"),
            pollen = POLLEN.mapNotNull { (key, name) -> value(key)?.let { name to it } }.toMap(),
            hourlyUs = index("us_aqi"),
            hourlyEu = index("european_aqi"),
        )
    }
}
