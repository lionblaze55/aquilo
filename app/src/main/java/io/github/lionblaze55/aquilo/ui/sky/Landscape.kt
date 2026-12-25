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

    /** This colour as an RGB float array, for per-pixel maths. */
    private fun Color.f() = floatArrayOf(red, green, blue)
    /** Linear blend between two RGB arrays. */
    private fun mixA(a: FloatArray, b: FloatArray, t: Float) = FloatArray(3) { a[it] + (b[it] - a[it]) * t }
    /** An RGB array scaled by [k]. */
    private fun scale(a: FloatArray, k: Float) = FloatArray(3) { a[it] * k }

    /**
     * Paints the still sky: gradient for the sun's altitude, the sun's glow near the horizon, the
     * textured cloud field on cloudy skies (with the sun painted under it), fog, and a little
     * dither to stop
     * banding. Pixel by pixel on the CPU; runs once per sky and is cached.
     */
    fun paint(sky: Sky, alt: Float, sunPos: Float, w: Int, h: Int): Bitmap {
        val p = skyPalette(sky, alt)
        val l = ((alt + 6f) / 20f).coerceIn(0.08f, 1f)
        val warm = (1f - abs(alt - 2f) / 9f).coerceAtLeast(0f)
        val cover = cover(sky)
        val glow = p.glow.f(); val lit = p.cloudLit.f(); val shade = p.cloudShade.f()
        var haze = mixA(p.mid.f(), glow, 0.42f)
        haze = mixA(haze, floatArrayOf(0.85f * l, 0.88f * l, 0.92f * l), 0.15f)
        val top = mixA(p.top.f(), haze, 0.2f * l)
        val mid = mixA(p.mid.f(), haze, 0.12f * l)
        val low = mixA(p.bottom.f(), haze, 0.22f)
        val sunX = 0.14f + 0.72f * sunPos
        val th = lerp(0.62f, 0.34f, cover)
        val fog = if (sky == Sky.FOG) 0.55f else 0f
        val glowK = 0.15f + 0.85f * warm
        val gx = FloatArray(w) { exp(-(((it + 0.5f) / w - sunX) / 0.4f).pow(2)) }
        // Cloudy skies: the sun is painted here, under the cloud deck, instead of being drawn on
        // top of it. It shines through the thin parts and gaps, lights the clouds around it, and
        // disappears behind the thick parts. (Clear and partly cloudy skies get the animated sun.)
        val sunK = bakedSun(sky) * (if (alt < 0f) ((alt + 3f) / 3f).coerceIn(0f, 1f) else 1f)
        val sunPx = sunX * w
        val sunPy = h * HORIZON * (0.85f - 0.72f * (alt / 50f).coerceIn(0f, 1f))
        val sunCore = w * 0.05f; val sunGlow = w * 0.2f; val sunBloom = w * 0.55f
        val sunWarm = (1f - ((alt - 1f) / 14f)).coerceIn(0f, 1f)
        val sunCol = floatArrayOf(1f, 1f - 0.06f * sunWarm, 1f - 0.2f * sunWarm)

        val out = IntArray(w * h)
        val c = FloatArray(3)
        for (y in 0 until h) {
            val v = (y + 0.5f) / h
            val gy = glowK * exp(-((1f - v) / 0.32f).pow(2))
            // Flat, gently foreshortened cloud field: wide masses up top, flatter bands lower down.
            val py = 5f + v * 3.6f + v * v * 1.6f
            val fade = 1f - 0.55f * v * v
            val hk = v.pow(2.2f) * 0.7f
            for (x in 0 until w) {
                val u = (x + 0.5f) / w
                if (v < 0.5f) { val k = v / 0.5f; for (i in 0..2) c[i] = top[i] + (mid[i] - top[i]) * k }
                else { val k = ((v - 0.5f) / 0.5f).pow(1.2f); for (i in 0..2) c[i] = mid[i] + (low[i] - mid[i]) * k }
                val gl = gy * gx[x]
                for (i in 0..2) c[i] += (glow[i] * 0.5f - c[i] * 0.3f) * gl
                var sunLight = 0f
                if (sunK > 0f) {
                    val dx = x + 0.5f - sunPx; val dy = y + 0.5f - sunPy
                    val d = sqrt(dx * dx + dy * dy)
                    val disc = sstep(sunCore, sunCore * 0.75f, d)
                    sunLight = sunK * (0.32f * exp(-(d / sunGlow).pow(2)) + 0.1f * exp(-(d / sunBloom).pow(2)))
                    for (i in 0..2) c[i] += (sunCol[i] - c[i]) * (disc * sunK).coerceAtMost(1f) + sunCol[i] * sunLight
                }
                if (cover > 0f) {
                    val px = u * 1.5f + (u - 0.5f) * v * 0.6f
                    val d = Noise.fbm(px * 1.3f + 2.1f, py * 1.3f, 11, 4)
                    val dens = sstep(th - 0.06f, th + 0.2f, d)
                    if (dens > 0.001f) {
                        val dup = Noise.fbm(px * 1.3f + 2.1f, (py - 0.22f) * 1.3f, 11, 4)
                        val light = (0.75f - (d - dup) * 2.2f).coerceIn(0f, 1f)
                        val m = light * 0.75f + 0.25f * (1f - ((d - th) * 2.5f).coerceIn(0f, 1f))
                        val a = dens * fade
                        for (i in 0..2) {
                            var cc = shade[i] + (lit[i] - shade[i]) * m
                            cc += (low[i] - cc) * hk
                            cc *= 0.9f // keeps white text readable over bright cloud
                            // Clouds near the sun glow, most where they're thin.
                            cc += sunCol[i] * sunLight * (0.8f - 0.5f * dens)
                            c[i] += (cc - c[i]) * a
                        }
                    }
                }
                if (fog > 0f) {
                    val fk = fog * (0.4f + 0.6f * sstep(0.1f, 0.7f, v))
                    for (i in 0..2) c[i] += (haze[i] * 1.05f - c[i]) * fk
                }
                // Dither: a sub-step of random brightness per pixel breaks up 8-bit banding in the
                // gradient. Done once here instead of a full-screen grain pass every frame.
                val dither = (Noise.value(x * 1.31f + 0.5f, y * 1.37f + 0.5f, 77) - 0.5f) * 1.6f
                val r = (c[0].coerceIn(0f, 1f) * 255f + 0.5f + dither).toInt().coerceIn(0, 255)
                val gg = (c[1].coerceIn(0f, 1f) * 255f + 0.5f + dither).toInt().coerceIn(0, 255)
                val b = (c[2].coerceIn(0f, 1f) * 255f + 0.5f + dither).toInt().coerceIn(0, 255)
                out[y * w + x] = (0xFF shl 24) or (r shl 16) or (gg shl 8) or b
            }
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return bmp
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
        // Same position as the live sun (SunArt).
        val cx = (0.14f + 0.72f * sunPos.coerceIn(0f, 1f)) * w
        val cy = h * HORIZON * (0.85f - 0.72f * (alt / 50f).coerceIn(0f, 1f))
        val k = if (alt < 0f) ((alt + 3f) / 3f).coerceIn(0f, 1f) else 1f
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
