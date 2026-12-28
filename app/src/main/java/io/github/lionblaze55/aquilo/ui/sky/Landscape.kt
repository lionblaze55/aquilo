/*
 * Paints the still part of the sky: colours, horizon glow, thick cloud and the sun behind it. Painted
 * once per kind of weather and light, off the main thread, and kept.
 */
package io.github.lionblaze55.aquilo.ui.sky

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import io.github.lionblaze55.aquilo.data.Sky
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The painted sky behind the weather: a soft gradient lit by the real sun altitude, with a
 * horizon glow and, in cloudy weather, a painterly cloud field. It's painted once per location
 * and light level (off the main thread) and cached; drifting clouds, sun, moon, stars and
 * precipitation are animated on top.
 */
internal object Landscape {
    /** Lower edge of the open sky where clouds, sun and stars sit, as a fraction of the screen height. */
    const val HORIZON = 0.62f

    /** Tests paint synchronously so screenshots are deterministic. */
    @Volatile var synchronous = false

    /** A painted sky: the full image and a small blurred copy for the frosted cards. */
    class Painted(val scene: ImageBitmap, val glass: ImageBitmap)

    private val cache = LruCache<String, Painted>(10)

    /**
     * Painted size. The sky is soft, so a fixed small canvas scaled to the screen looks the same
     * as one sized per view, and it lets the app paint skies before any view exists (at startup).
     */
    const val W = 360
    const val H = 800

    /**
     * Cache key for a painted sky. Altitude is rounded to a degree and sun position to a tenth, so
     * the sky is only repainted when the change would show.
     */
    fun key(sky: Sky, alt: Float, sunPos: Float, w: Int = W, h: Int = H) =
        "${sky.name}|${alt.roundToInt()}|${(sunPos * 10).roundToInt()}|$w|$h"

    /** The frosted-glass copy for a sky if it's already painted, so cards look right from the first frame. */
    fun cachedGlass(sky: Sky, alt: Float, sunPos: Float): ImageBitmap? = cache.get(key(sky, alt, sunPos))?.glass

    /** A painted sky by cache key, if it's been painted. */
    fun cached(key: String): Painted? = cache.get(key)

    /** The painted sky for a weather type and sun position, from the cache or painted now. */
    fun render(sky: Sky, alt: Float, sunPos: Float, w: Int = W, h: Int = H): Painted {
        val k = key(sky, alt, sunPos, w, h)
        cache.get(k)?.let { return it }
        val ra = alt.roundToInt().toFloat(); val rp = (sunPos * 10).roundToInt() / 10f
        val bmp = paint(sky, ra, rp, w, h)
        val p = Painted(bmp.asImageBitmap(), glass(withSunGlow(bmp, sky, ra, rp)).asImageBitmap())
        cache.put(k, p)
        return p
    }

    /** HAND-TUNING: how much of the painted sky is cloud for each weather (0 = clear, 1 = overcast). */
    private fun cover(sky: Sky) = when (sky) {
        Sky.CLEAR, Sky.PARTLY -> 0f
        Sky.CLOUDY -> 0.8f
        Sky.FOG -> 0.5f
        Sky.DRIZZLE -> 0.85f
        Sky.RAIN -> 0.92f
        Sky.HEAVY_RAIN -> 0.97f
        Sky.SNOW -> 0.85f
        Sky.SLEET -> 0.88f
        Sky.THUNDER -> 0.95f
    }

    /** HAND-TUNING: how strongly the sun is painted under the cloud deck (cloudy skies only). */
    private fun bakedSun(sky: Sky) = when (sky) {
        Sky.CLOUDY -> 0.85f
        Sky.FOG -> 0.7f
        else -> 0f
    }

    /** This colour as red, green and blue from 0 to 1, for working on single pixels. */
    private fun Color.rgb() = floatArrayOf(red, green, blue)
    /** Mixes two colours: [t] = 0 gives [a] and 1 gives [b]. */
    private fun mix(a: FloatArray, b: FloatArray, t: Float) = FloatArray(3) { a[it] + (b[it] - a[it]) * t }

    /**
     * Paints the still sky, pixel by pixel. Every pixel starts as the plain sky and then gets, in this
     * order: the glow at the horizon, the sun if it's behind cloud, the cloud, fog, and a little noise.
     *
     * It takes a moment, so it runs once for each sky, off the main thread, and the result is kept.
     */
    fun paint(sky: Sky, alt: Float, sunPos: Float, w: Int, h: Int): Bitmap {
        val colours = SkyColours(skyPalette(sky, alt), alt)
        val glow = HorizonGlow(colours.glow, alt, sunPos, w)
        val sun = SunBehindCloud(bakedSun(sky), alt, sunPos, w, h)
        val cloud = if (cover(sky) > 0f) PaintedCloud(colours, sun, cover(sky)) else null
        val pixels = IntArray(w * h)
        val c = FloatArray(3) // the pixel being painted
        for (y in 0 until h) {
            val down = (y + 0.5f) / h // 0 at the top of the screen, 1 at the bottom
            glow.startRow(down)
            cloud?.startRow(down)
            for (x in 0 until w) {
                colours.plainSky(c, down)
                glow.addTo(c, x)
                val sunlight = sun.addTo(c, x, y)
                cloud?.addTo(c, (x + 0.5f) / w, down, sunlight)
                if (sky == Sky.FOG) addFog(c, down, colours.haze)
                pixels[y * w + x] = dithered(c, x, y)
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(pixels, 0, w, 0, 0, w, h) }
    }

    /** The colours to paint one sky with. They're [p], softened by the haze in the air. */
    private class SkyColours(p: SkyPalette, alt: Float) {
        /** How light it is outside, from nearly 0 at night to 1 by day. */
        private val daylight = ((alt + 6f) / 20f).coerceIn(0.08f, 1f)
        val glow = p.glow.rgb()
        val haze = mix(mix(p.mid.rgb(), glow, 0.42f), floatArrayOf(0.85f * daylight, 0.88f * daylight, 0.92f * daylight), 0.15f)
        private val top = mix(p.top.rgb(), haze, 0.2f * daylight)
        private val middle = mix(p.mid.rgb(), haze, 0.12f * daylight)
        val bottom = mix(p.bottom.rgb(), haze, 0.22f)
        val cloudLit = p.cloudLit.rgb()
        val cloudShade = p.cloudShade.rgb()

        /** Sets [c] to the plain sky: top to middle in the upper half, middle to bottom in the lower. */
        fun plainSky(c: FloatArray, down: Float) {
            if (down < 0.5f) { val t = down / 0.5f; for (i in 0..2) c[i] = top[i] + (middle[i] - top[i]) * t }
            else { val t = ((down - 0.5f) / 0.5f).pow(1.2f); for (i in 0..2) c[i] = middle[i] + (bottom[i] - middle[i]) * t }
        }
    }

    /** The glow low in the sky under the sun. It's strongest around sunrise and sunset. */
    private class HorizonGlow(private val colour: FloatArray, alt: Float, sunPos: Float, w: Int) {
        private val strength = 0.15f + 0.85f * (1f - abs(alt - 2f) / 9f).coerceAtLeast(0f)
        /** Fades to both sides of the sun. */
        private val across = FloatArray(w) { exp(-(((it + 0.5f) / w - SunPlace.across(sunPos)) / 0.4f).pow(2)) }
        private var row = 0f

        /** Works out what's the same for a whole row. */
        fun startRow(down: Float) { row = strength * exp(-((1f - down) / 0.32f).pow(2)) }

        /** Adds the glow to a pixel. */
        fun addTo(c: FloatArray, x: Int) {
            val amount = row * across[x]
            for (i in 0..2) c[i] += (colour[i] * 0.5f - c[i] * 0.3f) * amount
        }
    }

    /**
     * The sun on cloudy skies. It's painted under the cloud instead of drawn on top of it, so it shines
     * through the thin parts and disappears behind the thick ones. Clear and partly cloudy skies have
     * the moving sun instead (SunArt.kt), and then [strength] is 0.
     */
    private class SunBehindCloud(strength: Float, alt: Float, sunPos: Float, w: Int, h: Int) {
        private val shown = strength * SunPlace.aboveHorizon(alt)
        private val centreX = SunPlace.across(sunPos) * w
        private val centreY = SunPlace.down(alt, h * HORIZON)
        // The disc, the glow around it and a wide faint bloom, as sizes in pixels.
        private val disc = w * 0.05f; private val glow = w * 0.2f; private val bloom = w * 0.55f
        private val warmth = SunPlace.warmth(alt)
        val colour = floatArrayOf(1f, 1f - 0.06f * warmth, 1f - 0.2f * warmth)

        /** Adds the sun to a pixel. Returns how much sunlight falls there, which also lights the cloud. */
        fun addTo(c: FloatArray, x: Int, y: Int): Float {
            if (shown <= 0f) return 0f
            val dx = x + 0.5f - centreX; val dy = y + 0.5f - centreY
            val distance = sqrt(dx * dx + dy * dy)
            val inDisc = sstep(disc, disc * 0.75f, distance)
            val light = shown * (0.32f * exp(-(distance / glow).pow(2)) + 0.1f * exp(-(distance / bloom).pow(2)))
            for (i in 0..2) c[i] += (colour[i] - c[i]) * (inDisc * shown).coerceAtMost(1f) + colour[i] * light
            return light
        }
    }

    /**
     * The painted cloud: noise with everything under a threshold cut away. More [cover] means a lower
     * threshold, so more cloud.
     */
    private class PaintedCloud(private val colours: SkyColours, private val sun: SunBehindCloud, cover: Float) {
        private val threshold = lerp(0.62f, 0.34f, cover)
        private var noiseY = 0f; private var fade = 0f; private var towardsHorizon = 0f

        /** Works out what's the same for a whole row. */
        fun startRow(down: Float) {
            // Rows get closer together further down, so clouds look flatter towards the horizon.
            noiseY = 5f + down * 3.6f + down * down * 1.6f
            fade = 1f - 0.55f * down * down
            towardsHorizon = down.pow(2.2f) * 0.7f
        }

        /** Adds the cloud to a pixel, lit by the [sunlight] that falls there. */
        fun addTo(c: FloatArray, across: Float, down: Float, sunlight: Float) {
            val noiseX = across * 1.5f + (across - 0.5f) * down * 0.6f
            val thickness = cloudNoise(noiseX, noiseY)
            val solid = sstep(threshold - 0.06f, threshold + 0.2f, thickness)
            if (solid <= 0.001f) return
            // Light comes from above. Where it's thinner just above this point, this is a lit top edge.
            val above = cloudNoise(noiseX, noiseY - 0.22f)
            val topLight = (0.75f - (thickness - above) * 2.2f).coerceIn(0f, 1f)
            val lit = topLight * 0.75f + 0.25f * (1f - ((thickness - threshold) * 2.5f).coerceIn(0f, 1f))
            val amount = solid * fade
            for (i in 0..2) {
                var cloud = colours.cloudShade[i] + (colours.cloudLit[i] - colours.cloudShade[i]) * lit
                cloud += (colours.bottom[i] - cloud) * towardsHorizon
                cloud *= 0.9f // keeps white text readable over bright cloud
                // Clouds near the sun glow, most where they're thin.
                cloud += sun.colour[i] * sunlight * (0.8f - 0.5f * solid)
                c[i] += (cloud - c[i]) * amount
            }
        }

        /** How thick the cloud is at a point, before the threshold. */
        private fun cloudNoise(x: Float, y: Float) = Noise.fbm(x * 1.3f + 2.1f, y * 1.3f, 11, 4)
    }

    /** Adds fog to a pixel, thicker lower down. */
    private fun addFog(c: FloatArray, down: Float, haze: FloatArray) {
        val amount = 0.55f * (0.4f + 0.6f * sstep(0.1f, 0.7f, down))
        for (i in 0..2) c[i] += (haze[i] * 1.05f - c[i]) * amount
    }

    /**
     * A finished pixel. A screen has only 256 steps of each colour, which shows as bands in a soft sky.
     * A little noise in the brightness hides them.
     */
    private fun dithered(c: FloatArray, x: Int, y: Int): Int {
        val noise = (Noise.value(x * 1.31f + 0.5f, y * 1.37f + 0.5f, 77) - 0.5f) * 1.6f
        /** One colour as a whole number from 0 to 255. */
        fun step(v: Float) = (v.coerceIn(0f, 1f) * 255f + 0.5f + noise).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (step(c[0]) shl 16) or (step(c[1]) shl 8) or step(c[2])
    }

    /**
     * On clear and partly cloudy skies the sun is drawn live on top of the painted sky, so the
     * frosted copy behind the cards wouldn't have it at all. This adds a soft, dim glow where the
     * sun is, so it shows faintly through a card instead of shining through or vanishing.
     */
    private fun withSunGlow(src: Bitmap, sky: Sky, alt: Float, sunPos: Float): Bitmap {
        if ((sky != Sky.CLEAR && sky != Sky.PARTLY) || alt <= -3f) return src
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val w = out.width.toFloat(); val h = out.height.toFloat()
        val cx = SunPlace.across(sunPos) * w
        val cy = SunPlace.down(alt, h * HORIZON)
        val k = SunPlace.aboveHorizon(alt)
        // HAND-TUNING: how bright the sun glows through a card (alpha) and how far (radius).
        val r = w * 0.32f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, r,
                intArrayOf(android.graphics.Color.argb((0.42f * k * 255).toInt(), 255, 250, 235),
                    android.graphics.Color.argb((0.12f * k * 255).toInt(), 255, 245, 225), 0),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        }
        android.graphics.Canvas(out).drawCircle(cx, cy, r, paint)
        return out
    }

    /** The frosted-glass copy: shrunk to a fifth and box-blurred three times. */
    private fun glass(src: Bitmap): Bitmap {
        val w = max(8, src.width / 5); val h = max(8, src.height / 5)
        val half = Bitmap.createScaledBitmap(src, max(8, src.width / 2), max(8, src.height / 2), true)
        val small = Bitmap.createScaledBitmap(half, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        repeat(3) { boxBlur(px, w, h, 3) }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** In-place box blur of radius [r] over packed ARGB pixels, horizontal then vertical. */
    private fun boxBlur(px: IntArray, w: Int, h: Int, r: Int) {
        val tmp = IntArray(px.size)
        /** One blur pass along rows or columns, using a running sum. */
        fun pass(src: IntArray, dst: IntArray, horizontal: Boolean) {
            val n = if (horizontal) w else h; val lines = if (horizontal) h else w
            for (line in 0 until lines) for (i in 0 until n) {
                var sr = 0; var sg = 0; var sb = 0; var cnt = 0
                for (k in -r..r) {
                    val j = (i + k).coerceIn(0, n - 1)
                    val p = if (horizontal) src[line * w + j] else src[j * w + line]
                    sr += (p shr 16) and 255; sg += (p shr 8) and 255; sb += p and 255; cnt++
                }
                val idx = if (horizontal) line * w + i else i * w + line
                dst[idx] = (0xFF shl 24) or ((sr / cnt) shl 16) or ((sg / cnt) shl 8) or (sb / cnt)
            }
        }
        pass(px, tmp, true); pass(tmp, px, false)
    }
}
