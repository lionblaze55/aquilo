/*
 * Colours. skyPalette() turns the real sun altitude plus the weather into the sky colours used by
 * the background, cards and widgets; edit the KEYS table to change how dawn, day, dusk and night look.
 */
package io.github.lionblaze55.aquilo.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.lionblaze55.aquilo.data.Sky

/** The app's accent blue: switches, sliders, selection marks. */
val AccentBlue = Color(0xFF3E91FF)

/** Colours for the light/dark list screens (locations, search, alerts). */
data class ListColors(
    val background: Color,
    val card: Color,
    val text: Color,
    val subText: Color,
    val divider: Color,
    val accent: Color,
)

/** Colours for the settings-style list screens, light or dark to match the system. */
val LocalListColors = staticCompositionLocalOf {
    ListColors(Color(0xFFF2F2F2), Color.White, Color(0xFF111111), Color(0xFF737373), Color(0x14000000), AccentBlue)
}

/** The app theme: Material colours with the accent blue, in light or dark to follow the system, and the matching list colours. */
@Composable
fun AquiloTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(
        primary = AccentBlue, background = Color.Black, surface = Color(0xFF171717),
        surfaceContainerHigh = Color(0xFF252525), onSurface = Color(0xFFFAFAFA),
    ) else lightColorScheme(
        primary = AccentBlue, background = Color(0xFFF2F2F2), surface = Color.White,
        surfaceContainerHigh = Color.White, onSurface = Color(0xFF111111),
    )
    val list = if (dark) ListColors(Color.Black, Color(0xFF171717), Color(0xFFFAFAFA), Color(0xFF9A9A9A), Color(0x1FFFFFFF), Color(0xFF5DA4FF))
    else ListColors(Color(0xFFF2F2F2), Color.White, Color(0xFF111111), Color(0xFF6F6F6F), Color(0x14000000), AccentBlue)
    androidx.compose.runtime.CompositionLocalProvider(LocalListColors provides list) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/**
 * Everything the sky needs for one moment: gradient stops, horizon glow, cloud lighting and
 * how visible the stars are.
 */
data class SkyPalette(
    val top: Color,
    val mid: Color,
    val bottom: Color,
    val glow: Color,
    val cloudLit: Color,
    val cloudShade: Color,
    val stars: Float,
    val sunAlt: Float,
) {
    val gradient: List<Color> get() = listOf(top, mid, bottom)
}

/** One stop in the sky colour table: the colours for a given sun altitude (see KEYS). */
private class Key(val alt: Float, val top: Long, val mid: Long, val bottom: Long, val glow: Long, val lit: Long, val shade: Long, val stars: Float)

// HAND-TUNING: clear-sky colours by sun altitude in degrees (night → blue hour → dusk → golden
// hour → day). Columns: altitude, sky top, middle, bottom, horizon glow, lit cloud, cloud shade,
// star visibility. Colours in between are blended smoothly; weather greys them (weatherShift).
// Keep "bottom" fairly dark: white card text sits on it (keepReadable() enforces a ceiling).
private val KEYS = listOf(
    Key(-18f, 0xFF04071A, 0xFF0A1330, 0xFF17264B, 0xFF1E2F5C, 0xFF4E5A78, 0xFF1A2134, 1f),
    Key(-9f, 0xFF0B1638, 0xFF223068, 0xFF4A4F8C, 0xFF7A6AAE, 0xFF67628F, 0xFF262A4C, 0.55f),
    Key(-3f, 0xFF1A2C5E, 0xFF5A4F88, 0xFFB86F6C, 0xFFFF9A68, 0xFFF4A889, 0xFF4E4370, 0.12f),
    Key(3f, 0xFF2A56A8, 0xFF7486BA, 0xFFD9935E, 0xFFFFBE78, 0xFFFFE0C2, 0xFF8A7B98, 0f),
    Key(14f, 0xFF1B5CC8, 0xFF3A82DA, 0xFF5E9CDE, 0xFFCFE4FF, 0xFFFFFFFF, 0xFFA9B8CC, 0f),
    Key(45f, 0xFF1150BE, 0xFF2A78D8, 0xFF4F94DE, 0xFFE3F0FF, 0xFFFFFFFF, 0xFFB3C2D4, 0f),
)

/** Blend between two colours. */
private fun mix(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, a.alpha + (b.alpha - a.alpha) * t,
)

/** Weather pulls the sky toward grey (g) and darkens it (k). */
private fun weatherShift(sky: Sky): Triple<Float, Float, Color> = when (sky) {
    Sky.CLEAR -> Triple(0f, 0f, Color.Gray)
    Sky.PARTLY -> Triple(0.14f, 0.03f, Color(0xFF8A96A8))
    Sky.CLOUDY -> Triple(0.62f, 0.14f, Color(0xFF7E8898))
    Sky.FOG -> Triple(0.72f, 0.02f, Color(0xFF8F98A3))
    Sky.DRIZZLE -> Triple(0.62f, 0.2f, Color(0xFF6F7D90))
    Sky.RAIN -> Triple(0.7f, 0.28f, Color(0xFF65748A))
    Sky.HEAVY_RAIN -> Triple(0.75f, 0.4f, Color(0xFF586579))
    Sky.SNOW -> Triple(0.55f, 0.06f, Color(0xFF8A9BB4))
    Sky.SLEET -> Triple(0.62f, 0.2f, Color(0xFF74839A))
    Sky.THUNDER -> Triple(0.72f, 0.48f, Color(0xFF5C5878))
}

/** Darkens a colour in small steps until white text on it is readable (luminance at most [maxLum]). */
private fun keepReadable(c: Color, maxLum: Float = 0.27f): Color {
    var x = c
    repeat(12) { if (x.luminance() > maxLum) x = Color(x.red * 0.94f, x.green * 0.94f, x.blue * 0.94f, x.alpha) }
    return x
}

/** Sky palette for a condition at a given sun altitude, interpolated smoothly. */
fun skyPalette(sky: Sky, sunAlt: Float): SkyPalette {
    val a = sunAlt.coerceIn(KEYS.first().alt, KEYS.last().alt)
    val hi = KEYS.indexOfFirst { it.alt >= a }.coerceAtLeast(1)
    val k0 = KEYS[hi - 1]; val k1 = KEYS[hi]
    val t = ((a - k0.alt) / (k1.alt - k0.alt)).coerceIn(0f, 1f)
    /** A colour from the two table stops either side of the current altitude, blended. */
    fun c(f: (Key) -> Long) = mix(Color(f(k0)), Color(f(k1)), t)
    val (g, k, grey) = weatherShift(sky)
    // Grey is lit by the sky: at night it's dark slate, by day a mid grey.
    val dayness = ((a + 6f) / 20f).coerceIn(0.12f, 1f)
    val greyNow = Color(grey.red * dayness, grey.green * dayness, grey.blue * dayness)
    /** A sky colour made safe for white text, optionally darker still. */
    fun w(col: Color, extraDark: Float = 0f): Color {
        val m = mix(col, greyNow, g)
        val d = 1f - k - extraDark
        return Color(m.red * d, m.green * d, m.blue * d)
    }
    return SkyPalette(
        top = w(c { it.top }, 0.04f),
        mid = w(c { it.mid }),
        bottom = keepReadable(w(c { it.bottom })),
        glow = mix(c { it.glow }, greyNow, g * 0.85f),
        cloudLit = mix(c { it.lit }, Color(0xFFC9D0DA).let { Color(it.red * dayness, it.green * dayness, it.blue * dayness) }, g * 0.5f).let {
            if (sky == Sky.THUNDER || sky == Sky.HEAVY_RAIN) Color(it.red * 0.72f, it.green * 0.72f, it.blue * 0.75f) else it
        },
        cloudShade = w(c { it.shade }, 0.1f),
        stars = (k0.stars + (k1.stars - k0.stars) * t) * (1f - g),
        sunAlt = a,
    )
}

/** Representative altitude for callers that only know day / night / golden hour. */
fun skyGradient(sky: Sky, night: Boolean, golden: Boolean): List<Color> =
    skyPalette(sky, if (night) -18f else if (golden) 3f else 35f).gradient

/** Live palette for a location right now, from the real sun position. */
fun io.github.lionblaze55.aquilo.data.WeatherBundle.palette(atMs: Long = skyNow()): SkyPalette {
    val alt = io.github.lionblaze55.aquilo.data.Astronomy.sunAltitude(atMs, place.lat, place.lon).toFloat()
    return skyPalette(io.github.lionblaze55.aquilo.data.Conditions.sky(current.code), alt)
}

/** Card fill that keeps white text readable: darkens bright skies, lightens dark ones. */
fun cardFillFor(sky: List<Color>): Color =
    if (sky.last().luminance() > 0.2f) Color.Black.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.12f)

/** The fill behind card content: a tint matched to the sky, or plain translucent white. */
val LocalCardFill = staticCompositionLocalOf { Color.White.copy(alpha = 0.13f) }

/** A blurred copy of the scene behind the page, and the window size it covers, for frosted cards. */
class Glass(val image: androidx.compose.ui.graphics.ImageBitmap, val size: androidx.compose.ui.unit.IntSize)

/** The frosted-glass image cards draw behind themselves, or null for plain translucent cards. */
val LocalGlass = androidx.compose.runtime.compositionLocalOf<Glass?> { null }

/** Tint laid over the frosted glass: a light frost, slightly darker on bright scenes for white text. */
fun glassTint(sky: List<Color>): Color =
    if (sky.last().luminance() > 0.2f) Color(0x24000000) else Color(0x1FFFFFFF)

/** Where the sun is for a location: altitude (°), horizontal position across the day (0..1) and moon phase. */
data class SkyArgs(val sunAlt: Float, val sunPos: Float, val moonPhase: Float)

/**
 * Sun altitude, the sun's position across today's daylight (0 sunrise, 1 sunset) and the moon
 * phase for this place at [atMs], for the sky.
 */
fun io.github.lionblaze55.aquilo.data.WeatherBundle.skyArgs(atMs: Long = skyNow()): SkyArgs {
    val alt = io.github.lionblaze55.aquilo.data.Astronomy.sunAltitude(atMs, place.lat, place.lon).toFloat()
    val d = todayDaily
    val now = atMs / 1000
    val pos = if (d != null && d.sunset > d.sunrise) ((now - d.sunrise).toFloat() / (d.sunset - d.sunrise)).coerceIn(-0.1f, 1.1f).coerceIn(0f, 1f) else 0.7f
    return SkyArgs(alt, pos, io.github.lionblaze55.aquilo.data.Astronomy.moonIllumination(atMs).phase.toFloat())
}

/** Clock for the sky; tests pin it to show a chosen time of day. */
@Volatile var skyClockOverride: Long? = null
fun skyNow(): Long = skyClockOverride ?: System.currentTimeMillis()
