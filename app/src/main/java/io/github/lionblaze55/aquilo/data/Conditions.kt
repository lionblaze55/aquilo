/*
 * Maps WMO weather codes to what the app shows: the sky type (drives the background), the icon
 * and the description text. Edit descriptions here.
 */
package io.github.lionblaze55.aquilo.data

/** Broad sky category, used for backgrounds. */
enum class Sky { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, HEAVY_RAIN, SNOW, SLEET, THUNDER }

/** Icon set drawn by WeatherIconPainter. */
enum class IconKind {
    SUN, MOON, SUN_SMALL_CLOUD, MOON_SMALL_CLOUD, SUN_CLOUD, MOON_CLOUD, CLOUD, OVERCAST, FOG,
    DRIZZLE, RAIN, HEAVY_RAIN, SHOWER_DAY, SHOWER_NIGHT, FREEZING_RAIN, SLEET,
    SNOW, HEAVY_SNOW, SNOW_SHOWER_DAY, SNOW_SHOWER_NIGHT, THUNDER, THUNDER_RAIN, HAIL,
    SUNRISE, SUNSET,
}

/** Maps WMO weather codes (as Open-Meteo reports them) to a sky, an icon and a description. */
object Conditions {

    /** The animated sky to show for a weather code. */
    fun sky(code: Int): Sky = when (code) {
        0, 1 -> Sky.CLEAR
        2 -> Sky.PARTLY
        3 -> Sky.CLOUDY
        45, 48 -> Sky.FOG
        51, 53, 55 -> Sky.DRIZZLE
        56, 57, 66, 67 -> Sky.SLEET
        61, 63, 80, 81 -> Sky.RAIN
        65, 82 -> Sky.HEAVY_RAIN
        71, 73, 75, 77, 85, 86 -> Sky.SNOW
        95, 96, 99 -> Sky.THUNDER
        else -> Sky.CLOUDY
    }

    /** The icon for a weather code, in its day or night version. */
    fun icon(code: Int, isDay: Boolean): IconKind = when (code) {
        0 -> if (isDay) IconKind.SUN else IconKind.MOON
        1 -> if (isDay) IconKind.SUN_SMALL_CLOUD else IconKind.MOON_SMALL_CLOUD
        2 -> if (isDay) IconKind.SUN_CLOUD else IconKind.MOON_CLOUD
        3 -> IconKind.OVERCAST
        45, 48 -> IconKind.FOG
        51, 53 -> IconKind.DRIZZLE
        55 -> IconKind.RAIN
        56, 57 -> IconKind.FREEZING_RAIN
        61, 63 -> IconKind.RAIN
        65 -> IconKind.HEAVY_RAIN
        66, 67 -> IconKind.SLEET
        71, 73, 77 -> IconKind.SNOW
        75 -> IconKind.HEAVY_SNOW
        80, 81 -> if (isDay) IconKind.SHOWER_DAY else IconKind.SHOWER_NIGHT
        82 -> IconKind.HEAVY_RAIN
        85, 86 -> if (isDay) IconKind.SNOW_SHOWER_DAY else IconKind.SNOW_SHOWER_NIGHT
        95 -> IconKind.THUNDER_RAIN
        96, 99 -> IconKind.HAIL
        else -> IconKind.CLOUD
    }

    /** Plain-language description of a weather code ("Light rain", "Partly cloudy"). */
    fun describe(code: Int, isDay: Boolean = true): String = when (code) {
        0 -> if (isDay) "Sunny" else "Clear"
        1 -> if (isDay) "Mostly sunny" else "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45 -> "Fog"
        48 -> "Freezing fog"
        51 -> "Light drizzle"
        53 -> "Drizzle"
        55 -> "Heavy drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Rain"
        65 -> "Heavy rain"
        66 -> "Light freezing rain"
        67 -> "Freezing rain"
        71 -> "Light snow"
        73 -> "Snow"
        75 -> "Heavy snow"
        77 -> "Snow grains"
        80 -> "Light showers"
        81 -> "Showers"
        82 -> "Heavy showers"
        85 -> "Snow showers"
        86 -> "Heavy snow showers"
        95 -> "Thunderstorms"
        96, 99 -> "Thunderstorms with hail"
        else -> "Cloudy"
    }

    /** Higher means more significant weather; used to pick a representative code. */
    fun severity(code: Int): Int = when (code) {
        0 -> 0; 1 -> 1; 2 -> 2; 3 -> 3; 45, 48 -> 4
        51 -> 5; 53 -> 6; 55 -> 7; 61 -> 8; 80 -> 8; 63 -> 9; 81 -> 9
        56, 57 -> 10; 66 -> 10; 71 -> 10; 85 -> 10; 77 -> 10
        65, 82 -> 11; 67 -> 11; 73 -> 11; 75, 86 -> 12
        95 -> 13; 96, 99 -> 14
        else -> 3
    }

    /** Whether a code means rain, drizzle, snow or storms. */
    fun isPrecip(code: Int) = code >= 51
    /** Whether a code means snow (including snow grains and snow showers). */
    fun isSnow(code: Int) = code in listOf(71, 73, 75, 77, 85, 86)

    /**
     * Representative code for a span of hours: the most common "sky" code, upgraded
     * to precipitation if precipitation is meaningful.
     */
    fun representative(codes: List<Int>): Int {
        if (codes.isEmpty()) return 3
        val precip = codes.filter { isPrecip(it) }
        if (precip.size >= 2 || precip.any { it >= 95 }) return precip.maxBy { severity(it) }
        val counts = codes.filter { !isPrecip(it) }.groupingBy { it }.eachCount()
        return counts.maxByOrNull { it.value }?.key ?: codes.max()
    }
}
