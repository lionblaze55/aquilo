/*
 * Unit choices and formatting (temperature, wind, pressure, distance, precipitation).
 */
package io.github.lionblaze55.aquilo.data

import java.util.Locale
import kotlin.math.roundToInt

/** Temperature unit shown in the app; [label] is what the settings list displays. */
enum class TempUnit(val label: String) { C("°C"), F("°F") }
/** Wind speed unit. Beaufort is shown as a force number rather than a speed. */
enum class WindUnit(val label: String) { KMH("km/h"), MPH("mph"), MS("m/s"), KN("kn"), BFT("Beaufort") }
/** Air pressure unit. */
enum class PressureUnit(val label: String) { HPA("hPa"), INHG("inHg"), MMHG("mmHg"), KPA("kPa") }
/** Rain and snow amount unit (snow is shown as melted water). */
enum class PrecipUnit(val label: String) { MM("mm"), IN("in") }
/** Distance unit, used for visibility and the moon's distance. */
enum class DistUnit(val label: String) { KM("km"), MI("mi") }
/** Which air quality index to show: the US EPA scale (0–500) or the European one (0–100+). */
enum class AqiScale(val label: String) { US("US AQI"), EU("European AQI") }

/** Formatting helpers. All raw data is metric (°C, km/h, hPa, mm, m). */
class Fmt(val s: AppSettings) {

    /** Temperature in the chosen unit, rounded to a whole degree. [c] is in °C. */
    fun tempValue(c: Double): Int = when (s.tempUnit) {
        TempUnit.C -> c.roundToInt()
        TempUnit.F -> (c * 9 / 5 + 32).roundToInt()
    }

    /** Temperature with a degree sign but no unit letter, as most of the UI shows it ("21°"). */
    fun temp(c: Double): String = "${tempValue(c)}°"
    /** Temperature with its unit ("21°C"), for places where the unit isn't obvious. */
    fun tempWithUnit(c: Double): String = "${tempValue(c)}${s.tempUnit.label}"

    /** Wind speed number in the chosen unit, without the unit. [kmh] is in km/h. */
    fun windValue(kmh: Double): String = when (s.windUnit) {
        WindUnit.KMH -> kmh.roundToInt().toString()
        WindUnit.MPH -> (kmh / 1.609344).roundToInt().toString()
        WindUnit.MS -> String.format(Locale.getDefault(), "%.1f", kmh / 3.6)
        WindUnit.KN -> (kmh / 1.852).roundToInt().toString()
        WindUnit.BFT -> beaufort(kmh).toString()
    }

    /** Short unit label for wind; Beaufort is abbreviated to "Bft". */
    fun windUnitLabel(): String = if (s.windUnit == WindUnit.BFT) "Bft" else s.windUnit.label
    /** Wind speed with its unit ("12 mph"). */
    fun wind(kmh: Double): String = "${windValue(kmh)} ${windUnitLabel()}"

    /** Pressure number in the chosen unit, without the unit. [hpa] is in hectopascals. */
    fun pressureValue(hpa: Double): String = when (s.pressureUnit) {
        PressureUnit.HPA -> hpa.roundToInt().toString()
        PressureUnit.INHG -> String.format(Locale.getDefault(), "%.2f", hpa * 0.02953)
        PressureUnit.MMHG -> (hpa * 0.750062).roundToInt().toString()
        PressureUnit.KPA -> String.format(Locale.getDefault(), "%.1f", hpa / 10)
    }

    /** Pressure with its unit ("1016 hPa"). */
    fun pressure(hpa: Double): String = "${pressureValue(hpa)} ${s.pressureUnit.label}"

    /** Rain or snow amount with its unit. [mm] is millimetres of water; small amounts keep one decimal. */
    fun precip(mm: Double): String = when (s.precipUnit) {
        PrecipUnit.MM -> if (mm < 10) String.format(Locale.getDefault(), "%.1f mm", mm) else "${mm.roundToInt()} mm"
        PrecipUnit.IN -> String.format(Locale.getDefault(), "%.2f in", mm / 25.4)
    }

    /** Snow depth with its unit: inches when precipitation is in inches, otherwise centimetres. */
    fun snow(cm: Double): String = when (s.precipUnit) {
        PrecipUnit.MM -> String.format(Locale.getDefault(), "%.1f cm", cm)
        PrecipUnit.IN -> String.format(Locale.getDefault(), "%.1f in", cm / 2.54)
    }

    /** Distance number in the chosen unit. [m] is in metres; one decimal below 10. */
    fun distValue(m: Double): String {
        val v = if (s.distUnit == DistUnit.KM) m / 1000 else m / 1609.344
        return if (v >= 10) v.roundToInt().toString() else String.format(Locale.getDefault(), "%.1f", v)
    }

    /** Distance with its unit ("16 km"). */
    fun dist(m: Double): String = "${distValue(m)} ${s.distUnit.label}"

    companion object {
        /** Beaufort force (0–12) for a wind speed in km/h. */
        fun beaufort(kmh: Double): Int {
            val limits = doubleArrayOf(1.0, 6.0, 12.0, 20.0, 29.0, 39.0, 50.0, 62.0, 75.0, 89.0, 103.0, 118.0)
            limits.forEachIndexed { i, l -> if (kmh < l) return i }
            return 12
        }

        /** Compass point (N, NNE, … NNW) for a direction in degrees. */
        fun compass(deg: Int): String {
            val dirs = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
            return dirs[((deg % 360 + 360) % 360 / 22.5 + 0.5).toInt() % 16]
        }
    }
}
