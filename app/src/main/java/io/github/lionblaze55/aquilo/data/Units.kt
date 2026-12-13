/*
 * Unit choices and formatting (temperature, wind, pressure, distance, precipitation).
 */
package io.github.lionblaze55.aquilo.data

import java.util.Locale
import kotlin.math.roundToInt

enum class TempUnit(val label: String) { C("°C"), F("°F") }
enum class WindUnit(val label: String) { KMH("km/h"), MPH("mph"), MS("m/s"), KN("kn"), BFT("Beaufort") }
enum class PressureUnit(val label: String) { HPA("hPa"), INHG("inHg"), MMHG("mmHg"), KPA("kPa") }
enum class PrecipUnit(val label: String) { MM("mm"), IN("in") }
enum class DistUnit(val label: String) { KM("km"), MI("mi") }
enum class AqiScale(val label: String) { US("US AQI"), EU("European AQI") }

/** Formatting helpers. All raw data is metric (°C, km/h, hPa, mm, m). */
class Fmt(val s: AppSettings) {

    fun tempValue(c: Double): Int = when (s.tempUnit) {
        TempUnit.C -> c.roundToInt()
        TempUnit.F -> (c * 9 / 5 + 32).roundToInt()
    }

    fun temp(c: Double): String = "${tempValue(c)}°"
    fun tempWithUnit(c: Double): String = "${tempValue(c)}${s.tempUnit.label}"

    fun windValue(kmh: Double): String = when (s.windUnit) {
        WindUnit.KMH -> kmh.roundToInt().toString()
        WindUnit.MPH -> (kmh / 1.609344).roundToInt().toString()
        WindUnit.MS -> String.format(Locale.getDefault(), "%.1f", kmh / 3.6)
        WindUnit.KN -> (kmh / 1.852).roundToInt().toString()
        WindUnit.BFT -> beaufort(kmh).toString()
    }

    fun windUnitLabel(): String = if (s.windUnit == WindUnit.BFT) "Bft" else s.windUnit.label
    fun wind(kmh: Double): String = "${windValue(kmh)} ${windUnitLabel()}"

    fun pressureValue(hpa: Double): String = when (s.pressureUnit) {
        PressureUnit.HPA -> hpa.roundToInt().toString()
        PressureUnit.INHG -> String.format(Locale.getDefault(), "%.2f", hpa * 0.02953)
        PressureUnit.MMHG -> (hpa * 0.750062).roundToInt().toString()
        PressureUnit.KPA -> String.format(Locale.getDefault(), "%.1f", hpa / 10)
    }

    fun pressure(hpa: Double): String = "${pressureValue(hpa)} ${s.pressureUnit.label}"

    fun precip(mm: Double): String = when (s.precipUnit) {
        PrecipUnit.MM -> if (mm < 10) String.format(Locale.getDefault(), "%.1f mm", mm) else "${mm.roundToInt()} mm"
        PrecipUnit.IN -> String.format(Locale.getDefault(), "%.2f in", mm / 25.4)
    }

    fun distValue(m: Double): String {
        val v = if (s.distUnit == DistUnit.KM) m / 1000 else m / 1609.344
        return if (v >= 10) v.roundToInt().toString() else String.format(Locale.getDefault(), "%.1f", v)
    }

    fun dist(m: Double): String = "${distValue(m)} ${s.distUnit.label}"

    companion object {
        fun beaufort(kmh: Double): Int {
            val limits = doubleArrayOf(1.0, 6.0, 12.0, 20.0, 29.0, 39.0, 50.0, 62.0, 75.0, 89.0, 103.0, 118.0)
            limits.forEachIndexed { i, l -> if (kmh < l) return i }
            return 12
        }

        fun compass(deg: Int): String {
            val dirs = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
            return dirs[((deg % 360 + 360) % 360 / 22.5 + 0.5).toInt() % 16]
        }
    }
}
