/*
 * The moving sky behind everything. See README.md in this folder.
 *
 * Speed matters here: this draws on every frame. Never create objects inside onDrawBehind; build
 * them in drawWithCache, or once in SkyArt.
 */
package io.github.lionblaze55.aquilo.ui.sky

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.lionblaze55.aquilo.data.Sky
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The sky for one kind of weather, filling the screen. With [animated] false it's a still picture.
 *
 * [sunAlt] is the sun's height in degrees and [sunPos] where it is between sunrise (0) and sunset
 * (1). Without [sunAlt], [night] and [golden] decide the light. [moonPhase] draws the moon at night.
 * [dim] darkens the sky as cards scroll over it. [onGlass] gets a blurred copy for frosted cards.
 */
@Composable
fun WeatherBackground(
    sky: Sky,
    night: Boolean,
    golden: Boolean,
    animated: Boolean,
    modifier: Modifier = Modifier,
    dim: () -> Float = { 0f },
    windKmh: Double = 10.0,
    windDir: Int = 270,
    sunAlt: Float? = null,
    sunPos: Float = 0.72f,
    moonPhase: Float? = null,
    /** How much of the sun (glow, rays, disc) to show, 0..1. The Moon mode sky has none. */
    sunShown: () -> Float = { 1f },
    /** Draw the drifting clouds. Off for the Moon mode sky, which is always clear. */
    clouds: Boolean = true,
    /** How hard it's raining or snowing (mm/h); sets how many drops or flakes are shown. Null uses the weather type's default. */
    precipRate: Double? = null,
    onGlass: (ImageBitmap?) -> Unit = {},
) {
    val alt = sunAlt ?: if (night) -18f else if (golden) 3f else 35f
    val colors = remember(sky, alt.roundToInt()) { skyPalette(sky, alt.roundToInt().toFloat()) }
    val scene = remember(sky) { scene(sky) }
    val time = frameClock(animated)
    val painted = rememberPaintedSky(sky, alt, sunPos)
    LaunchedEffect(painted.now) { onGlass(painted.now?.glass) }

    val rainCount = scene.rainCount(precipRate); val snowCount = scene.snowCount(precipRate)
    val particles = remember(sky, rainCount, snowCount) { Particles(sky, if (animated) rainCount else rainCount / 2, snowCount) }
    // How far things are blown sideways: -1 is a storm to the left, 1 one to the right.
    val drift = remember(windKmh, windDir) { (sin(Math.toRadians(windDir + 180.0)) * min(windKmh, 60.0) / 60.0).toFloat() }
    val heavyRain = sky == Sky.HEAVY_RAIN || sky == Sky.THUNDER || (precipRate ?: 0.0) >= 7.6
    // Cloudy skies have their sun painted behind the cloud (Landscape), not drawn here.
    val clearish = sky == Sky.CLEAR || sky == Sky.PARTLY

    Spacer(modifier.fillMaxSize().clipToBounds().drawWithCache {
        // Built once per size and light. Creating anything per frame causes stutters.
        val horizonY = size.height * Landscape.HORIZON
        val haze = mix(colors.mid, colors.glow, 0.42f)
        val plainSky = Brush.verticalGradient(0f to mix(colors.top, haze, 0.2f), 0.5f to mix(colors.mid, haze, 0.12f),
            1f to mix(colors.bottom, haze, 0.22f))
        val sun = if (clearish && alt > -3f) SunArt(this, (0.14f + 0.72f * sunPos.coerceIn(0f, 1f)) * size.width, alt, horizonY, 1f) else null
        val moon = moonPhase?.takeIf { clearish && alt < -4f }?.let { MoonArt(this, it, colors.stars, horizonY) }
        // Distant clouds melt into the haze, near ones are brighter.
        val farTint = ColorFilter.tint(mix(colors.cloudLit, haze, 0.55f), BlendMode.Modulate)
        val nearTint = ColorFilter.tint(mix(colors.cloudLit, haze, 0.1f), BlendMode.Modulate)
        val cloudLight = if (alt < -6f) 0.55f else 1f
        val scrimHeight = 110f * density
        val scrim = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent), 0f, scrimHeight)
        onDrawBehind {
            val t = time.floatValue
            drawPaintedSky(painted, plainSky)
            if (colors.stars > 0.02f) drawStars(particles.stars, t, colors.stars, animated)
            moon?.draw(this)
            val sunK = sunShown()
            if (sunK > 0.01f) sun?.draw(this, t, animated, sunK)
            if (clouds) {
                if (scene.farClouds > 0f) drawCloudLayer(SkyArt.layers[0], t, 0.003f, drift, horizonY * 0.42f, horizonY * 0.5f, farTint,
                    scene.farClouds * cloudLight)
                if (scene.nearClouds > 0f) drawCloudLayer(SkyArt.layers[1], t, 0.007f, drift, -horizonY * 0.06f, horizonY * 0.78f, nearTint,
                    scene.nearClouds * cloudLight)
            }
            if (scene.fog) drawFog(t, horizonY)
            if (scene.lightning && animated) lightningFlash(t).let { if (it > 0f) drawLightning(t, it, horizonY) }
            val dimmed = dim().coerceIn(0f, 1f)
            val fade = 1f - 0.6f * dimmed
            if (particles.rain.isNotEmpty()) drawRain(particles.rain, t, drift, heavyRain, fade)
            if (particles.snow.isNotEmpty()) drawSnow(particles.snow, t, drift, fade)
            // Keeps the status bar icons readable on bright skies.
            drawRect(scrim, size = Size(size.width, scrimHeight))
            if (dimmed > 0f) drawRect(Color.Black.copy(alpha = 0.12f * dimmed))
        }
    })
}

/** Seconds since the sky appeared, ticking every frame while [animated]. */
@Composable
private fun frameClock(animated: Boolean): FloatState {
    val time = remember { mutableFloatStateOf(24f) }
    if (animated) LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        // Every display frame: capping at 60 on 120 Hz screens made the sky judder against scrolling.
        while (true) withFrameNanos { time.floatValue = 24f + (it - start) / 1_000_000_000f }
    }
    return time
}

/** The painted sky that's showing, and the one it's fading from. */
private class PaintedSky(first: Landscape.Painted?) {
    var now by mutableStateOf(first)
    var before by mutableStateOf<Landscape.Painted?>(null)
    val reveal = Animatable(1f)
}

/**
 * The painted sky for this weather. If it's already painted it's there on the first frame (the app
 * paints skies while it starts). Otherwise it's painted in the background and fades in.
 */
@Composable
private fun rememberPaintedSky(sky: Sky, alt: Float, sunPos: Float): PaintedSky {
    val key = Landscape.key(sky, alt, sunPos)
    val shown = remember { PaintedSky(Landscape.cached(key) ?: if (Landscape.synchronous) Landscape.render(sky, alt, sunPos) else null) }
    LaunchedEffect(key) {
        val ready = Landscape.cached(key) ?: withContext(Dispatchers.Default) { Landscape.render(sky, alt, sunPos) }
        if (ready === shown.now) return@LaunchedEffect
        shown.before = shown.now
        shown.now = ready
        if (!Landscape.synchronous) { shown.reveal.snapTo(0f); shown.reveal.animateTo(1f, tween(450)) }
        shown.before = null
    }
    return shown
}

/** Draws the painted sky, over the previous one or a [plain] gradient while it fades in. */
private fun DrawScope.drawPaintedSky(sky: PaintedSky, plain: Brush) {
    /** Stretches a painted sky over the screen. */
    fun paint(p: Landscape.Painted, alpha: Float) = drawImage(p.scene, IntOffset.Zero, IntSize(p.scene.width, p.scene.height), IntOffset.Zero,
        IntSize(size.width.toInt(), size.height.toInt()), alpha = alpha, filterQuality = FilterQuality.Low)
    val now = sky.now; val reveal = sky.reveal.value
    if (now == null || reveal < 1f) sky.before?.let { paint(it, 1f) } ?: drawRect(plain)
    if (now != null) paint(now, reveal)
}

/** Where the raindrops, snowflakes and stars are. The same every time for each kind of weather. */
private class Particles(sky: Sky, rainCount: Int, snowCount: Int) {
    private val r = Random(sky.ordinal * 97 + 3)
    val rain = List(rainCount) { Particle(r.nextFloat(), r.nextFloat(), r.nextFloat().let { it * it }, r.nextFloat(), 0) }
    val snow = List(snowCount) { Particle(r.nextFloat(), r.nextFloat(), r.nextFloat().let { it * it }, r.nextFloat() * 6.28f, r.nextInt(3)) }
    val stars = List(120) { Particle(r.nextFloat(), r.nextFloat() * Landscape.HORIZON * 0.95f, r.nextFloat(), r.nextFloat() * 6.28f, r.nextInt(5)) }
}
