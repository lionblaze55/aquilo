/*
 * How much cloud, rain, snow, fog and lightning each kind of weather gets. Change the numbers in
 * scene() to taste; everything else adapts. The painted clouds behind are set in Landscape.cover()
 * and the colours in SkyColors.kt.
 */
package io.github.lionblaze55.aquilo.ui.sky

import io.github.lionblaze55.aquilo.data.Sky
import kotlin.math.ln
import kotlin.math.roundToInt

/** What moves in the sky for each kind of weather. */
internal fun scene(sky: Sky) = when (sky) {
    Sky.CLEAR -> Scene(farClouds = 0.3f)
    Sky.PARTLY -> Scene(nearClouds = 0.95f, farClouds = 0.8f)
    Sky.CLOUDY -> Scene(nearClouds = 0.55f)
    Sky.FOG -> Scene(fog = true)
    Sky.DRIZZLE -> Scene(nearClouds = 0.45f, rain = 110)
    Sky.RAIN -> Scene(nearClouds = 0.45f, rain = 220)
    Sky.HEAVY_RAIN -> Scene(nearClouds = 0.4f, rain = 340)
    Sky.SNOW -> Scene(nearClouds = 0.45f, snow = 200)
    Sky.SLEET -> Scene(nearClouds = 0.45f, rain = 110, snow = 150)
    Sky.THUNDER -> Scene(nearClouds = 0.4f, rain = 260, lightning = true)
}

/** What moves in the sky for one kind of weather. */
internal data class Scene(
    /** The near clouds drifting across the upper sky (0 = none, 1 = solid). */
    val nearClouds: Float = 0f,
    /** The far clouds, lower, smaller and slower (0 = none). */
    val farClouds: Float = 0f,
    /** Raindrops on screen at once, when the forecast doesn't say how hard it rains. */
    val rain: Int = 0,
    /** Snowflakes on screen at once, when the forecast doesn't say how hard it snows. */
    val snow: Int = 0,
    val fog: Boolean = false,
    val lightning: Boolean = false,
) {
    /** Raindrops for a rate in mm per hour. Rounded, so small changes don't rebuild the rain. */
    fun rainCount(rate: Double?): Int =
        if (rain == 0 || rate == null) rain else (dropsFor(rate) * (if (snow > 0) 0.5f else 1f)).roundTo(10)

    /** Snowflakes for a rate in mm per hour of melted water. */
    fun snowCount(rate: Double?): Int =
        if (snow == 0 || rate == null) snow else (flakesFor(rate) * (if (rain > 0) 0.8f else 1f)).roundTo(10)
}

/**
 * Raindrops on screen for a rate in mm per hour. Light rain is about 0.5 mm/h, moderate 2.5, heavy 8+. Snow is measured as melted
 * water, so 1 mm/h is already steady snow. Logarithmic: the step from none to light shows the most.
 */
private fun dropsFor(rate: Double): Float = (25 + 175 * ln(1 + rate.coerceAtLeast(0.0))).toFloat().coerceIn(25f, 480f)

/** Snowflakes on screen for a snowfall rate in mm/h of water; same idea as [dropsFor]. */
private fun flakesFor(rate: Double): Float = (50 + 170 * ln(1 + 1.5 * rate.coerceAtLeast(0.0))).toFloat().coerceIn(50f, 480f)

/** Rounded to the nearest [step], and at least [step]. */
private fun Float.roundTo(step: Int): Int = ((this / step).roundToInt() * step).coerceAtLeast(step)
