/*
 * The sky behind the pages on the main screen.
 */
package io.github.lionblaze55.aquilo.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.Sky
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.sky.WeatherBackground
import io.github.lionblaze55.aquilo.ui.sky.skyArgs
import kotlin.math.abs
import kotlin.math.floor

/**
 * What the pages tell the sky behind them, and the blurred skies they get back for their frosted
 * cards. The maps have a place's id as the key.
 */
internal class SkyLinks {
    /** How far a page has scrolled past its header (0..1), which darkens its sky. */
    val scrolled = mutableStateMapOf<String, Float>()
    /** Moon mode: how much of the moon's clear sky a page shows (1 on the moon, 0 at the weather). */
    val moonSky = mutableStateMapOf<String, Float>()
    /** A blurred copy of each place's sky. */
    val glass = mutableStateMapOf<String, ImageBitmap>()
    /** A blurred copy of the moon's sky. */
    var moonGlass by mutableStateOf<ImageBitmap?>(null)
    /** The size of the sky on screen. */
    var size by mutableStateOf(IntSize.Zero)
}

/** The sky behind all pages. It fades between places as you swipe instead of moving along. */
@Composable
internal fun SharedSky(places: List<Place>, weather: Map<String, WeatherBundle>, settings: AppSettings, pager: PagerState, links: SkyLinks) {
    /** The page on the left and how far it has been swiped away (0..1). */
    fun position() = pager.currentPage + pager.currentPageOffsetFraction
    val left by remember(places.size) { derivedStateOf { floor(position()).toInt().coerceIn(0, places.lastIndex) } }
    // Moon mode: how much of the moon's sky to show, blended between the two pages.
    val moonSky = if (settings.moonMode) remember(places) {
        derivedStateOf {
            val a = links.moonSky[places[left].id] ?: 1f
            val b = places.getOrNull(left + 1)?.let { links.moonSky[it.id] ?: 1f } ?: a
            a + (b - a) * (position() - left).coerceIn(0f, 1f)
        }
    } else null
    // The real sky doesn't need to move while the moon's sky covers it completely.
    val covered by remember(moonSky) { derivedStateOf { (moonSky?.value ?: 0f) > 0.999f } }
    // The sky that's coming in only moves while it's being swiped into view.
    val swiping by remember { derivedStateOf { pager.isScrollInProgress || pager.currentPageOffsetFraction != 0f } }

    Box(Modifier.fillMaxSize().onSizeChanged { links.size = it }) {
        listOf(left, left + 1).filter { it in places.indices }.forEach { i ->
            val id = places[i].id
            key(id) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (i == left) 1f else (position() - left).coerceIn(0f, 1f) }) {
                    PlaceSky(weather[id], settings, animated = settings.animatedBackground && (i == left || swiping) && !covered,
                        dim = { links.scrolled[id] ?: 0f }, onGlass = { if (it != null) links.glass[id] = it })
                }
            }
        }
        if (moonSky != null) {
            val shown by remember(moonSky) { derivedStateOf { moonSky.value > 0.001f } }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = moonSky.value }) {
                MoonSky(weather[places[left].id], settings.animatedBackground && shown) { links.moonGlass = it }
            }
        }
    }
}

/** Changes every five minutes, to redo what depends on the time. */
private fun fiveMinutes() = Clock.nowMs() / 300_000

/** The sky as it is at a place right now, or a pleasant one while there's no weather yet. */
@Composable
internal fun PlaceSky(b: WeatherBundle?, settings: AppSettings, animated: Boolean, dim: () -> Float = { 0f }, onGlass: (ImageBitmap?) -> Unit) {
    val args = remember(b?.fetchedAt, fiveMinutes()) { b?.skyArgs() }
    WeatherBackground(
        sky = b?.let { Conditions.sky(it.current.code) } ?: Sky.PARTLY,
        night = b?.isNightNow ?: false,
        golden = b?.let { isGolden(it) } ?: false,
        animated = animated, dim = dim,
        windKmh = b?.current?.windSpeed ?: 10.0,
        windDir = b?.current?.windDir ?: 270,
        precipRate = remember(b?.fetchedAt, fiveMinutes()) { b?.precipRateNow() },
        sunAlt = args?.sunAlt, sunPos = args?.sunPos ?: DEFAULT_SUN_POS,
        // In Moon mode the big moon is already on the page.
        moonPhase = if (settings.moonMode) null else args?.moonPhase,
        onGlass = onGlass,
    )
}

/** Moon mode's sky: clear and at the real time of day, with no sun or clouds behind the moon. */
@Composable
internal fun MoonSky(b: WeatherBundle?, animated: Boolean, onGlass: (ImageBitmap?) -> Unit) {
    val args = remember(b?.fetchedAt, fiveMinutes()) { b?.skyArgs() }
    val sunAlt = args?.sunAlt ?: NIGHT_SUN_ALT
    WeatherBackground(Sky.CLEAR, night = sunAlt < -4f, golden = false, animated = animated, sunAlt = sunAlt,
        sunPos = args?.sunPos ?: DEFAULT_SUN_POS, sunShown = { 0f }, clouds = false, onGlass = onGlass)
}

/** Where the sun is when there's no forecast to tell. */
private const val DEFAULT_SUN_POS = 0.72f

/** The sun's height in degrees on a fully dark night. */
internal const val NIGHT_SUN_ALT = -18f

/** Whether it's within 40 minutes of sunrise or sunset at this place (the golden-hour sky). */
private fun isGolden(b: WeatherBundle): Boolean {
    val now = Clock.nowSec()
    val d = b.todayDaily?.takeIf { it.noSunTimes == null } ?: return false
    return abs(now - d.sunrise) < 40 * 60 || abs(now - d.sunset) < 40 * 60
}
