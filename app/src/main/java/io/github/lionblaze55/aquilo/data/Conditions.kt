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
    DRIZZLE, RAIN, HEAVY_RAIN, SHOWER_DAY, SHOWER_NIGHT, FREEZING_DRIZZLE, FREEZING_RAIN, RAIN_SOME_SNOW, SNOW_SOME_RAIN,
    SNOW, HEAVY_SNOW, SNOW_SHOWER_DAY, SNOW_SHOWER_NIGHT, THUNDER, THUNDER_RAIN, HAIL,
    SUNRISE, SUNSET,
}

/**
 * Maps WMO weather codes (as Open-Meteo reports them) to a sky, an icon and a description.
 *
 * Those codes are 0 to 99 and Open-Meteo has none for rain and snow together, so there are two of our
 * own: [RAIN_SOME_SNOW] and [SNOW_SOME_RAIN].
 */
object Conditions {
    /** Our own code: rain and snow in the same hour or the same day, with more rain. */
    const val RAIN_SOME_SNOW = 168
    /** Our own code: rain and snow in the same hour or the same day, with more snow. */
    const val SNOW_SOME_RAIN = 171

    /** The animated sky to show for a weather code. */
    fun sky(code: Int): Sky = when (code) {
        0, 1 -> Sky.CLEAR
        2 -> Sky.PARTLY
        3 -> Sky.CLOUDY
        45, 48 -> Sky.FOG
        51, 53, 55 -> Sky.DRIZZLE
        56, 57, 66, 67, RAIN_SOME_SNOW, SNOW_SOME_RAIN -> Sky.SLEET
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
        56, 57 -> IconKind.FREEZING_DRIZZLE
        61, 63 -> IconKind.RAIN
        65 -> IconKind.HEAVY_RAIN
        66, 67 -> IconKind.FREEZING_RAIN
        RAIN_SOME_SNOW -> IconKind.RAIN_SOME_SNOW
        SNOW_SOME_RAIN -> IconKind.SNOW_SOME_RAIN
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
        RAIN_SOME_SNOW -> "Rain and some snow"
        SNOW_SOME_RAIN -> "Snow and some rain"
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

    /** A shorter [describe] for widgets and the list of places. The icon next to it shows the rest. */
    fun shortName(code: Int, isDay: Boolean = true): String = when (code) {
        66 -> "Freezing rain"
        86 -> "Snow showers"
        96, 99 -> "Thunderstorms"
        RAIN_SOME_SNOW, SNOW_SOME_RAIN -> "Rain and snow"
        else -> describe(code, isDay)
    }

    /** Higher means more significant weather; used to pick a representative code. */
    fun severity(code: Int): Int = when (code) {
        0 -> 0; 1 -> 1; 2 -> 2; 3 -> 3; 45, 48 -> 4
        51 -> 5; 53 -> 6; 55 -> 7; 61 -> 8; 80 -> 8; 63 -> 9; 81 -> 9
        71, 77, 85 -> 10; RAIN_SOME_SNOW, SNOW_SOME_RAIN -> 10
        65, 82 -> 11; 73 -> 11; 56, 57, 66, 67 -> 11; 75, 86 -> 12
        95 -> 13; 96, 99 -> 14
        else -> 3
    }

    /** Whether a code means rain, drizzle, snow or storms. */
    fun isPrecip(code: Int) = code >= 51
    /** Whether a code means only snow (including snow grains and snow showers). */
    fun isSnow(code: Int) = code in listOf(71, 73, 75, 77, 85, 86)
    /** Whether a code means rain and snow together. */
    fun isMixed(code: Int) = code == RAIN_SOME_SNOW || code == SNOW_SOME_RAIN
    /** Whether a code means rain that freezes on the ground. */
    fun isFreezing(code: Int) = code in listOf(56, 57, 66, 67)
    /** Ice and thunderstorms. One hour of these is worth knowing about. */
    private fun isDangerous(code: Int) = isFreezing(code) || code in listOf(95, 96, 99)

    /**
     * An hour's code, corrected if it was part rain and part snow. The forecast calls such an hour snow
     * even when it's nearly all rain. [precip] is everything that fell, in mm of water, and [snowfall]
     * the snow in cm.
     */
    fun withMix(code: Int, precip: Double, snowfall: Double): Int {
        // Some models don't say how much snow there is, and then it's 0.
        if (!isPrecip(code) || isDangerous(code) || precip < 0.1 || snowfall <= 0.0) return code
        val snowShare = snowfall / CM_SNOW_PER_MM / precip
        return when {
            snowShare >= 0.8 -> code
            snowShare >= 0.5 -> SNOW_SOME_RAIN
            snowShare >= 0.2 || isSnow(code) -> RAIN_SOME_SNOW
            else -> code
        }
    }

    /** How many cm of snow 1 mm of water makes. Open-Meteo uses the same number everywhere. */
    private const val CM_SNOW_PER_MM = 0.7

    /**
     * One code that sums up several hours, for the icon of a day or a night. It shows what most of the
     * hours are like and not the worst one, so a little snow at the end of a rainy day isn't a snow day:
     *
     * - Rain and snow together give one of the two mixed codes, whichever there's more of.
     * - A short shower on a bright day keeps the sun in the icon.
     * - One hour of light rain or snow is left out.
     * - Ice and thunder always show, except when there's heavy snow too.
     */
    fun representative(codes: List<Int>): Int {
        if (codes.isEmpty()) return 3
        val sky = codes.filter { !isPrecip(it) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val danger = codes.filter { isDangerous(it) }.maxByOrNull { severity(it) }
        val wet = codes.filter { isPrecip(it) && !isDangerous(it) }
        val usual = if (wet.isEmpty()) sky else wetCode(wet, sky, codes.size)
        return if (danger != null && (usual == null || severity(danger) >= severity(usual))) danger else usual ?: 3
    }

    /** [representative] for the [wet] hours out of [total]. [sky] is what the dry hours are like. */
    private fun wetCode(wet: List<Int>, sky: Int?, total: Int): Int {
        val isLight = wet.all { it in listOf(51, 53, 61, 71, 77, 80, 85) }
        if (wet.size == 1 && isLight && sky != null) return sky
        // From 0 for only rain to 1 for only snow.
        val snowShare = wet.map {
            when { isSnow(it) -> 1.0; it == SNOW_SOME_RAIN -> 0.7; it == RAIN_SOME_SNOW -> 0.3; else -> 0.0 }
        }.average()
        if (snowShare > 0.0 && snowShare < 1.0) return if (snowShare < 0.5) RAIN_SOME_SNOW else SNOW_SOME_RAIN
        // As strong as it is for at least a quarter of the time, so one downpour isn't a day of heavy rain.
        val code = wet.sortedBy { severity(it) }.let { it[it.size * 3 / 4] }
        val isShort = wet.size * 3 <= total && sky != null && sky <= 2
        return when {
            !isShort -> code
            code in listOf(51, 53, 55, 61) -> 80
            code == 63 -> 81
            code in listOf(71, 73, 77) -> 85
            else -> code
        }
    }
}
