/*
 * The animated sky behind everything. Two layers:
 *   1. Landscape: a painted sky (gradient, horizon glow, a textured cloud field on cloudy skies with
 *      the sun under it), painted once per weather and light level on a background thread, cached,
 *      and shared with the frosted cards (with a dim sun glow added to their copy).
 *   2. The live layer on top: two seamless cloud layers drifting with the wind, the sun, moon,
 *      stars, rain and snow (as much as is actually falling), fog and lightning.
 * Per-weather amounts are in the scene() table (search "HAND-TUNING"). Performance rule: nothing
 * in the per-frame draw block should allocate; build brushes, paths and bitmaps in drawWithCache
 * or once in SkyArt.
 */
package io.github.lionblaze55.aquilo.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.lionblaze55.aquilo.data.Sky
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Small, fast value noise used to paint the scene. */
internal object Noise {
    /** A repeatable pseudo-random value in 0..1 for lattice point ([x], [y]) and seed [s]. */
    private fun hash(x: Int, y: Int, s: Int): Float {
        var h = x * 374761393 + y * 668265263 + s * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }

    /** Smooth value noise at ([x], [y]): random values on a grid, blended with a smoothstep. */
    fun value(x: Float, y: Float, s: Int): Float {
        val fx = floor(x); val fy = floor(y)
        val xi = fx.toInt(); val yi = fy.toInt()
        val xf = x - fx; val yf = y - fy
        val u = xf * xf * (3 - 2 * xf); val v = yf * yf * (3 - 2 * yf)
        val a = hash(xi, yi, s); val b = hash(xi + 1, yi, s); val c = hash(xi, yi + 1, s); val d = hash(xi + 1, yi + 1, s)
        return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v
    }

    /**
     * Fractal noise: [oct] layers of value noise, each twice as fine and half as strong. Gives the
     * clouds their billowy detail.
     */
    fun fbm(x: Float, y: Float, s: Int, oct: Int = 5): Float {
        var sum = 0f; var amp = 0.5f; var f = 1f; var norm = 0f
        for (i in 0 until oct) { sum += amp * value(x * f, y * f, s + i * 17); norm += amp; amp *= 0.5f; f *= 2.03f }
        return sum / norm
    }
}

/** Smoothstep from [a] to [b] (works with a > b too, as a falling edge). */
private fun sstep(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** Linear blend from [a] to [b]. */
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
/** Linear blend between two colours, alpha included. */
private fun lerpColor(a: Color, b: Color, t: Float) = Color(lerp(a.red, b.red, t), lerp(a.green, b.green, t), lerp(a.blue, b.blue, t), lerp(a.alpha, b.alpha, t))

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

    private val cache = android.util.LruCache<String, Painted>(10)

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
     * dither to
     * stop banding. Pixel by pixel on the CPU; runs once per sky and is cached.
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
                    val d = kotlin.math.sqrt(dx * dx + dy * dy)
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

    /** A small, heavily blurred copy for the frosted cards. */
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
            shader = android.graphics.RadialGradient(cx, cy, r,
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

/** Pre-rendered soft sprites for the animated layer. */
internal object SkyArt {
    /** Build sprites off the main thread at startup so the first frame doesn't stall. */
    fun warm() { layers; fog; bokeh; streak; flakes; softFlakes }

    /** Cloud layers that tile sideways: [0] far (smaller, sparser), [1] near (bigger clouds). */
    val layers: List<ImageBitmap> by lazy { listOf(cloudLayer(3, far = true), cloudLayer(9, far = false)).map { it.asImageBitmap() } }
    val fog: ImageBitmap by lazy { fogBitmap().asImageBitmap() }
    val bokeh: ImageBitmap by lazy { bokehBitmap().asImageBitmap() }
    val streak: ImageBitmap by lazy { streakBitmap().asImageBitmap() }
    /** Crisp six-armed snow crystals in three designs. */
    val flakes: List<ImageBitmap> by lazy { (0 until 3).map { flakeBitmap(it, blur = 0f).asImageBitmap() } }
    /** The same crystals out of focus, for flakes passing close to the "camera". */
    val softFlakes: List<ImageBitmap> by lazy { (0 until 3).map { flakeBitmap(it, blur = 5f).asImageBitmap() } }

    /**
     * A snow crystal: six arms with side branches (design 0: fern-like dendrite, 1: plate tips,
     * 2: simple star), drawn white with a faint glow so it reads against any sky.
     */
    private fun flakeBitmap(design: Int, blur: Float): Bitmap {
        val n = 128; val c0 = n / 2f; val arm = n * 0.42f
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val path = android.graphics.Path()
        for (i in 0 until 6) {
            val m = android.graphics.Matrix().apply { setRotate(i * 60f, c0, c0) }
            val a = android.graphics.Path()
            a.moveTo(c0, c0); a.lineTo(c0, c0 - arm)
            val branches = when (design) { 0 -> listOf(0.35f to 0.26f, 0.55f to 0.22f, 0.75f to 0.14f); 1 -> listOf(0.5f to 0.18f); else -> listOf(0.62f to 0.2f) }
            branches.forEach { (at, len) ->
                val y = c0 - arm * at
                val l = arm * len
                a.moveTo(c0, y); a.lineTo(c0 - l * 0.866f, y - l * 0.5f)
                a.moveTo(c0, y); a.lineTo(c0 + l * 0.866f, y - l * 0.5f)
            }
            a.transform(m)
            path.addPath(a)
        }
        val stroke = n * (if (design == 2) 0.05f else 0.04f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = android.graphics.Color.WHITE
        }
        // Faint glow, then the crystal.
        p.strokeWidth = stroke * 2.6f; p.alpha = 70; p.maskFilter = BlurMaskFilter(stroke * 1.6f + blur, BlurMaskFilter.Blur.NORMAL)
        c.drawPath(path, p)
        p.strokeWidth = stroke; p.alpha = 255; p.maskFilter = if (blur > 0f) BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) else null
        c.drawPath(path, p)
        p.style = Paint.Style.FILL
        if (design == 1) {
            // Hexagonal plates on the arm tips and in the middle.
            fun hex(cx: Float, cy: Float, r: Float) {
                val h = android.graphics.Path()
                for (k in 0 until 6) {
                    val ang = Math.toRadians(30.0 + k * 60.0)
                    val x = cx + r * kotlin.math.cos(ang).toFloat(); val y = cy + r * kotlin.math.sin(ang).toFloat()
                    if (k == 0) h.moveTo(x, y) else h.lineTo(x, y)
                }
                h.close(); c.drawPath(h, p)
            }
            hex(c0, c0, n * 0.09f)
            for (i in 0 until 6) {
                val ang = Math.toRadians(-90.0 + i * 60.0)
                hex(c0 + arm * kotlin.math.cos(ang).toFloat(), c0 + arm * kotlin.math.sin(ang).toFloat(), n * 0.045f)
            }
        } else c.drawCircle(c0, c0, stroke * 1.3f, p)
        return bmp
    }

    /**
     * A soft, painterly cumulus: a noisy puff with a flat base, lit from above by how much
     * cloud lies over each point. Near-white, so the sky palette can tint it.
     */
    // Value noise that repeats every [period] cells across, so a cloud layer tiles seamlessly.
    private fun pvalue(x: Float, y: Float, period: Int, s: Int): Float {
        val fx = floor(x); val fy = floor(y)
        val xi = ((fx.toInt() % period) + period) % period; val yi = fy.toInt()
        val xj = (xi + 1) % period
        val xf = x - fx; val yf = y - fy
        val u = xf * xf * (3 - 2 * xf); val v = yf * yf * (3 - 2 * yf)
        /** Lattice value for a wrapped grid point. */
        fun h(a: Int, b: Int): Float {
            var k = a * 374761393 + b * 668265263 + s * 1442695041
            k = (k xor (k ushr 13)) * 1274126177
            k = k xor (k ushr 16)
            return (k and 0xFFFFFF) / 16777215f
        }
        val a = h(xi, yi); val b = h(xj, yi); val c = h(xi, yi + 1); val d = h(xj, yi + 1)
        return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v
    }

    /** Fractal version of [pvalue], still repeating every [period] cells (each octave doubles it). */
    private fun pfbm(x: Float, y: Float, period: Int, s: Int, oct: Int): Float {
        var sum = 0f; var amp = 0.5f; var f = 1; var norm = 0f
        for (i in 0 until oct) { sum += amp * pvalue(x * f, y * f, period * f, s + i * 17); norm += amp; amp *= 0.5f; f *= 2 }
        return sum / norm
    }

    /**
     * A cloud layer, textured and lit like the painted cloud deck (Landscape.paint): fractal noise
     * cut into clouds, lit from above by how fast the density rises, with the clouds stretched
     * sideways and thinning out towards the top and bottom of the strip. Repeats seamlessly
     * sideways so it can scroll forever.
     */
    private fun cloudLayer(seed: Int, far: Boolean, w: Int = 1024, h: Int = 380): Bitmap {
        // HAND-TUNING: noise cells across the strip (more = smaller clouds) and how much is cloud.
        val period = if (far) 11 else 6
        val cut = if (far) 0.54f else 0.52f
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val u = x.toFloat() / w; val v = (y + 0.5f) / h
            val env = sstep(0f, 0.3f, v) * sstep(1f, 0.62f, v)
            if (env <= 0f) continue
            val nx = u * period; val ny = v * period * 1.1f + seed * 3.1f
            val d = pfbm(nx, ny, period, seed, 5)
            val field = d - (1f - env) * 0.3f
            val a = sstep(cut, cut + 0.17f, field)
            if (a <= 0.003f) continue
            val dup = pfbm(nx, ny - 0.3f, period, seed, 5)
            val light = (0.75f - (d - dup) * 2.2f).coerceIn(0f, 1f)
            val m = light * 0.75f + 0.25f * (1f - ((field - cut) * 2.5f).coerceIn(0f, 1f))
            val under = 1f - 0.12f * sstep(0.5f, 0.95f, v)
            val r0 = ((0.64f + 0.36f * m) * under).coerceIn(0f, 1f)
            val g0 = ((0.67f + 0.33f * m) * under).coerceIn(0f, 1f)
            val b0 = ((0.73f + 0.27f * m) * under).coerceIn(0f, 1f)
            out[y * w + x] = ((a * 255f).toInt() shl 24) or ((r0 * 255f).toInt() shl 16) or ((g0 * 255f).toInt() shl 8) or (b0 * 255f).toInt()
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** A soft horizontal haze band, stretched across the screen for fog. */
    private fun fogBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(1000, 200, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; maskFilter = BlurMaskFilter(30f, BlurMaskFilter.Blur.NORMAL) }
        c.drawRoundRect(RectF(60f, 70f, 940f, 130f), 30f, 30f, p)
        p.alpha = 150
        c.drawRoundRect(RectF(240f, 40f, 700f, 90f), 25f, 25f, p)
        return bmp
    }

    /** A soft round dot with a bright centre: star glints, falling snow and bokeh. */
    private fun bokehBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(32f, 32f, 32f, intArrayOf(0xFFFFFFFF.toInt(), 0xAAFFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
        android.graphics.Canvas(bmp).drawCircle(32f, 32f, 32f, p)
        return bmp
    }

    /** A thin vertical streak that fades at both ends: one raindrop. */
    private fun streakBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(4, 160, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, 160f, intArrayOf(0x00FFFFFF, 0x88FFFFFF.toInt(), 0xEEFFFFFF.toInt()), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        }
        android.graphics.Canvas(bmp).drawRoundRect(RectF(0f, 0f, 4f, 160f), 2f, 2f, p)
        return bmp
    }

}

/**
 * One raindrop, snowflake or star: position (0..1), depth [z] (0 far, 1 near), a random
 * [phase] and which of the [variant] designs to use.
 */
private class Particle(val x: Float, val y: Float, val z: Float, val phase: Float, val variant: Int)

// =============================================================================================
// HAND-TUNING: what each kind of weather shows. Edit freely; everything else adapts.
//   nearClouds  the near cloud layer drifting across the upper sky (0 = none, 1 = solid)
//   farClouds   the far cloud layer, lower and smaller, drifting more slowly (0 = none)
//   rain        raindrops on screen at once (more = heavier rain, a bit more GPU work)
//   snow        snowflakes on screen at once
//   fog         drifting fog bands
//   lightning   periodic flashes and a bolt
// How cloudy the *painted* sky is lives in Landscape.cover(); its colours come from
// skyPalette() in Theme.kt.
// =============================================================================================
private data class Scene(
    val nearClouds: Float = 0f,
    val farClouds: Float = 0f,
    val rain: Int = 0,
    val snow: Int = 0,
    val fog: Boolean = false,
    val lightning: Boolean = false,
)

// HAND-TUNING: raindrops and snowflakes on screen for a precipitation rate (mm/h, water
// equivalent). Light rain is about 0.5 mm/h, moderate 2.5, heavy 8+. Snow is measured as melted
// water, so 1 mm/h is already steady snow. Logarithmic: the step from none to light shows the most.
private fun dropsFor(rate: Double): Float = (25 + 175 * ln(1 + rate.coerceAtLeast(0.0))).toFloat().coerceIn(25f, 480f)
/** Snowflakes on screen for a snowfall rate in mm/h of water; same idea as [dropsFor]. */
private fun flakesFor(rate: Double): Float = (50 + 170 * ln(1 + 1.5 * rate.coerceAtLeast(0.0))).toFloat().coerceIn(50f, 480f)
/** Rounded to the nearest [step], and at least [step]. */
private fun Float.roundTo(step: Int): Int = ((this / step).roundToInt() * step).coerceAtLeast(step)

/** Which effects each weather type gets: cloud layers, rain, snow, fog, lightning. HAND-TUNING. */
private fun scene(sky: Sky) = when (sky) {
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

/**
 * Full-screen weather sky: a painted sky (see [Landscape]) with
 * drifting clouds, the sun or a real-looking moon, stars, rain, snow, fog and
 * lightning animated on top. The sky stays put while the cards scroll over it.
 *
 * Animation reads a frame clock only in the draw phase, so it never recomposes. With
 * [animated] false it's a still frame. [onGlass] receives a blurred copy for the frosted cards.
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
    val pal = remember(sky, alt.roundToInt()) { skyPalette(sky, alt.roundToInt().toFloat()) }
    val sc = remember(sky) { scene(sky) }
    val time = remember { mutableFloatStateOf(24f) }
    if (animated) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            // Every display frame: capping at 60 on 120 Hz screens made the sky judder against scrolling.
            while (true) withFrameNanos { time.floatValue = 24f + (it - start) / 1_000_000_000f }
        }
    }
    val key = Landscape.key(sky, alt, sunPos)
    // If the sky is already painted (it usually is: the app paints skies while it starts), use it
    // on the very first frame. Otherwise paint it in the background and cross-fade it in.
    val initial = remember { Landscape.cached(key) ?: if (Landscape.synchronous) Landscape.render(sky, alt, sunPos) else null }
    var painted by remember { mutableStateOf(initial) }
    var previous by remember { mutableStateOf<Landscape.Painted?>(null) }
    val reveal = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(key) {
        val ready = Landscape.cached(key) ?: withContext(Dispatchers.Default) { Landscape.render(sky, alt, sunPos) }
        if (ready !== painted) {
            previous = painted
            painted = ready
            if (Landscape.synchronous) reveal.snapTo(1f)
            else { reveal.snapTo(0f); reveal.animateTo(1f, androidx.compose.animation.core.tween(450)) }
            previous = null
        }
    }
    LaunchedEffect(painted) { onGlass(painted?.glass) }

    // More rain or snow falling means more on screen. Rounded so small changes don't rebuild it.
    val rainCount = if (sc.rain == 0 || precipRate == null) sc.rain
        else (dropsFor(precipRate) * (if (sc.snow > 0) 0.5f else 1f)).roundTo(10)
    val snowCount = if (sc.snow == 0 || precipRate == null) sc.snow
        else (flakesFor(precipRate) * (if (sc.rain > 0) 0.8f else 1f)).roundTo(10)
    val parts = remember(sky, rainCount, snowCount) {
        val r = Random(sky.ordinal * 97 + 3)
        object {
            val rain = List(if (animated) rainCount else (rainCount * 0.5f).toInt()) { Particle(r.nextFloat(), r.nextFloat(), r.nextFloat().let { it * it }, r.nextFloat(), 0) }
            val snow = List(snowCount) { Particle(r.nextFloat(), r.nextFloat(), r.nextFloat().let { it * it }, r.nextFloat() * 6.28f, r.nextInt(3)) }
            val stars = List(120) { Particle(r.nextFloat(), r.nextFloat() * Landscape.HORIZON * 0.95f, r.nextFloat(), r.nextFloat() * 6.28f, r.nextInt(5)) }
        }
    }
    val drift = remember(windKmh, windDir) {
        val toward = Math.toRadians((windDir + 180).toDouble())
        (sin(toward) * min(windKmh, 60.0) / 60.0).toFloat()
    }
    val haze = remember(pal) { lerpColor(pal.mid, pal.glow, 0.42f) }
    val cloudFilters = remember(pal) {
        // Far → near: distant clouds melt into the haze, near ones are brighter.
        listOf(0.55f, 0.3f, 0.1f).map { k -> ColorFilter.tint(lerpColor(pal.cloudLit, haze, k), BlendMode.Modulate) }
    }
    val clearish = sky == Sky.CLEAR || sky == Sky.PARTLY
    val sunX = 0.14f + 0.72f * sunPos.coerceIn(0f, 1f)

    androidx.compose.foundation.layout.Spacer(modifier.fillMaxSize().clipToBounds().drawWithCache {
        // Gradients and shapes that only change with size or light level are built here once,
        // not every frame: per-frame allocations are what cause periodic hitches.
        val horizonY = size.height * Landscape.HORIZON
        val fallback = Brush.verticalGradient(0f to lerpColor(pal.top, haze, 0.2f), 0.5f to lerpColor(pal.mid, haze, 0.12f), 1f to lerpColor(pal.bottom, haze, 0.22f))
        val scrimH = 110f * density
        val scrim = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent), 0f, scrimH)
        // Cloudy skies have their sun painted under the cloud deck (Landscape.paint), not on top.
        val showSun = clearish && alt > -3f
        val sun = if (showSun) SunArt(this, sunX * size.width, alt, horizonY, 1f) else null
        val moonGlow = if (clearish && alt < -4f && moonPhase != null) {
            val c = Offset(size.width * 0.76f, horizonY * 0.2f); val r = size.width * 0.055f * 4f
            Brush.radialGradient(listOf(Color(0xFFDDE6FF).copy(alpha = 0.22f * pal.stars), Color.Transparent), c, r)
        } else null
        onDrawBehind {
            val t = time.floatValue
            val pt = painted
            val k = reveal.value
            val under = previous
            if (pt == null || k < 1f) {
                if (under != null) drawImage(under.scene, IntOffset.Zero, IntSize(under.scene.width, under.scene.height), IntOffset.Zero,
                    IntSize(size.width.toInt(), size.height.toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
                else drawRect(fallback)
            }
            if (pt != null) drawImage(pt.scene, IntOffset.Zero, IntSize(pt.scene.width, pt.scene.height), IntOffset.Zero,
                IntSize(size.width.toInt(), size.height.toInt()), alpha = k, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)

            if (pal.stars > 0.02f) drawStars(parts.stars, t, pal.stars, animated)
            if (moonGlow != null && moonPhase != null) drawMoon(moonPhase, pal.stars, horizonY, moonGlow)
            val sunK = sunShown()
            if (sunK > 0.01f) sun?.draw(this, t, animated, sunK)
            if (clouds) {
                val night = if (alt < -6f) 0.55f else 1f
                if (sc.farClouds > 0f) drawCloudLayer(SkyArt.layers[0], t, 0.003f, drift, horizonY * 0.42f, horizonY * 0.5f, cloudFilters[0], sc.farClouds * night)
                if (sc.nearClouds > 0f) drawCloudLayer(SkyArt.layers[1], t, 0.007f, drift, -horizonY * 0.06f, horizonY * 0.78f, cloudFilters[2], sc.nearClouds * night)
            }

            val flash = if (sc.lightning && animated) lightningFlash(t) else 0f
            if (sc.fog) drawFog(t, horizonY)
            if (flash > 0f) drawLightning(t, flash, horizonY)
            val d = dim().coerceIn(0f, 1f)
            val fade = 1f - 0.6f * d
            if (parts.rain.isNotEmpty()) drawRain(parts.rain, t, drift, sky == Sky.HEAVY_RAIN || sky == Sky.THUNDER || (precipRate ?: 0.0) >= 7.6, fade)
            if (parts.snow.isNotEmpty()) drawSnow(parts.snow, t, drift, fade)
            // Status bar scrim keeps system icons legible on bright skies.
            drawRect(scrim, size = Size(size.width, scrimH))
            if (d > 0f) drawRect(Color.Black.copy(alpha = 0.12f * d))
        }
    })
}

/** The sun's glow, rays and disc, built once per size and position and then just stamped each frame. */
private class SunArt(scope: androidx.compose.ui.draw.CacheDrawScope, x: Float, val alt: Float, horizonY: Float, strength: Float) {
    val c: Offset
    val bloomR: Float; val glowR: Float; val coreR: Float
    val bloom: Brush; val glow: Brush; val core: Brush
    val rays: Path?; val rayBrush: Brush?
    val k: Float
    init {
        val w = scope.size.width
        val height = (alt / 50f).coerceIn(0f, 1f)
        c = Offset(x, horizonY * (0.85f - 0.72f * height))
        val warm = (1f - ((alt - 1f) / 14f)).coerceIn(0f, 1f)
        val coreC = lerpColor(Color(0xFFFFFFFF), Color(0xFFFFE7C4), warm)
        val halo = lerpColor(Color(0xFFFFFBEB), Color(0xFFFFB27A), warm)
        val below = if (alt < 0f) ((alt + 3f) / 3f).coerceIn(0f, 1f) else 1f
        k = below * strength
        bloomR = w * 0.75f; glowR = w * 0.2f; coreR = w * 0.056f
        bloom = Brush.radialGradient(listOf(halo.copy(alpha = 0.42f * k), halo.copy(alpha = 0.12f * k), Color.Transparent), c, bloomR)
        glow = Brush.radialGradient(listOf(coreC.copy(alpha = 0.85f * k), halo.copy(alpha = 0.3f * k), Color.Transparent), c, glowR)
        core = Brush.radialGradient(0f to coreC.copy(alpha = k), 0.6f to coreC.copy(alpha = k), 1f to coreC.copy(alpha = 0f), center = c, radius = coreR)
        if (strength > 0.5f && alt > 4f) {
            // All ten rays as one shape around the sun, faded by one radial gradient.
            rays = Path().apply {
                for (i in 0 until 10) {
                    val ang = Math.toRadians(i * 36.0 + (if (i % 2 == 0) 0.0 else 9.0))
                    val len = w * (if (i % 2 == 0) 0.4f else 0.24f)
                    val wd = w * 0.006f
                    val dx = kotlin.math.sin(ang).toFloat(); val dy = kotlin.math.cos(ang).toFloat()
                    moveTo(c.x - dy * wd, c.y + dx * wd); lineTo(c.x + dx * len, c.y + dy * len); lineTo(c.x + dy * wd, c.y - dx * wd); close()
                }
            }
            rayBrush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.1f * k), Color.White.copy(alpha = 0.03f * k), Color.Transparent), c, w * 0.4f)
        } else { rays = null; rayBrush = null }
    }

    /** Draws the sun: bloom, glow, rays (slowly turning when animated) and core. [shown] fades it. */
    fun draw(d: DrawScope, t: Float, animated: Boolean, shown: Float = 1f) = with(d) {
        val pulse = (if (animated) 0.95f + 0.05f * sin(t * 0.6f) else 1f) * shown
        drawCircle(bloom, bloomR, c, alpha = shown)
        drawCircle(glow, glowR, c, alpha = pulse)
        if (rays != null && rayBrush != null) rotate(if (animated) t * 1.2f else 12f, c) { drawPath(rays, rayBrush, alpha = pulse) }
        drawCircle(core, coreR, c, alpha = shown)
    }
}

private val FlashFilter = ColorFilter.tint(Color(0xFFE8EEFF), BlendMode.SrcIn)

/**
 * One cloud layer: a wide strip (two screens across) that repeats seamlessly, scrolled sideways
 * with the wind. Clouds move as one continuous sky, like real cloud cover, instead of separate
 * lumps sliding past.
 */
private fun DrawScope.drawCloudLayer(img: ImageBitmap, t: Float, speed: Float, drift: Float, top: Float, height: Float, tint: ColorFilter, alpha: Float) {
    val w = size.width * 2f
    val dir = if (drift < 0) -1f else 1f
    val v = size.width * speed * (1f + abs(drift) * 2f) * dir
    var x = (t * v) % w
    if (x > 0) x -= w
    val src = IntSize(img.width, img.height)
    while (x < size.width) {
        // Each copy starts exactly where the last one ended (both edges rounded the same way).
        // Overlapping them by even one pixel draws that column twice, which shows as a thin
        // bright vertical line through the clouds.
        val left = x.roundToInt(); val right = (x + w).roundToInt()
        drawImage(img, IntOffset.Zero, src, IntOffset(left, top.roundToInt()), IntSize(right - left, height.roundToInt()),
            alpha = alpha.coerceAtMost(1f), colorFilter = tint)
        x += w
    }
}

/** Draws the moon in the sky (when Moon mode isn't showing it): its phase disc and a soft glow. */
private fun DrawScope.drawMoon(phase: Float, visibility: Float, horizonY: Float, glow: Brush) {
    val c = Offset(size.width * 0.76f, horizonY * 0.2f)
    val r = size.width * 0.055f
    drawCircle(glow, r * 4f, c)
    val img = MoonRender.disc(phase, 160)
    drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset((c.x - r).toInt(), (c.y - r).toInt()), IntSize((r * 2).toInt(), (r * 2).toInt()),
        alpha = visibility.coerceIn(0f, 1f), filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
}

private val StarColors = listOf(Color.White, Color.White, Color(0xFFDDE7FF), Color(0xFFFFF1DA), Color(0xFFCFE0FF))

/** Draws the stars, twinkling when animated. [visibility] fades them in through dusk. */
private fun DrawScope.drawStars(stars: List<Particle>, t: Float, visibility: Float, animated: Boolean) {
    stars.forEach { s ->
        val tw = if (animated) 0.45f + 0.55f * abs(sin(t * (0.4f + s.z * 1.4f) + s.phase)) else 0.5f + 0.5f * s.z
        val r = (0.45f + s.z * 1.0f) * density
        val heightFade = 1f - (s.y / Landscape.HORIZON) * 0.7f
        val a = (tw * (0.3f + 0.65f * s.z) * visibility * heightFade).coerceIn(0f, 1f)
        val p = Offset(s.x * size.width, s.y * size.height)
        val col = StarColors[s.variant]
        drawCircle(col.copy(alpha = a), r, p)
        if (s.z > 0.95f) {
            val g = SkyArt.bokeh; val gs = (r * 10f).toInt()
            drawImage(g, IntOffset.Zero, IntSize(g.width, g.height), IntOffset((p.x - gs / 2).toInt(), (p.y - gs / 2).toInt()), IntSize(gs, gs), alpha = a * 0.3f)
        }
    }
    if (!animated || visibility < 0.6f) return
    val period = 11f
    val k = (t / period).toInt()
    val ph = (t % period) / 0.9f
    if (ph < 1f) {
        // Position from a hash of the streak number: no Random object per frame.
        val r1 = Noise.value(k * 0.37f + 0.5f, 1.5f, 31); val r2 = Noise.value(k * 0.37f + 0.5f, 7.5f, 37)
        val start = Offset(size.width * (0.2f + r1 * 0.6f), size.height * (0.03f + r2 * 0.12f))
        val v = Offset(-size.width * 0.35f, size.height * 0.1f)
        val head = start + v * ph
        val tail = start + v * max(0f, ph - 0.25f)
        val a = sin(ph * PI).toFloat()
        drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.85f * a)), tail, head), tail, head, 1.4f * density, StrokeCap.Round)
    }
}

/** Draws the falling rain: streaks at several depths, longer and wider up close, slanted by the wind. */
private fun DrawScope.drawRain(rain: List<Particle>, t: Float, drift: Float, heavy: Boolean, fade: Float) {
    val angle = (drift * 18f).coerceIn(-18f, 18f)
    val img = SkyArt.streak
    rotate(-angle, Offset(size.width / 2, size.height / 2)) {
        val extra = size.height * 0.25f
        val left = -extra; val width = size.width + extra * 2
        rain.forEach { d ->
            val z = d.z
            val len = size.height * lerp(0.03f, if (heavy) 0.1f else 0.085f, z)
            val w = density * lerp(0.7f, 1.7f, z)
            val speed = size.height * lerp(1.1f, if (heavy) 2.8f else 2.3f, z)
            val total = size.height + len + extra
            val y = ((d.y * total + t * speed) % total) - len - extra / 2
            val x = left + d.x * width
            drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(x.toInt(), y.toInt()), IntSize(w.toInt().coerceAtLeast(1), len.toInt()),
                alpha = lerp(0.14f, 0.42f, z) * fade)
        }
    }
}

/**
 * Snow as you'd see it falling: lots of small soft specks at different depths, and closer up a
 * few small real snow crystals, turning as they fall.
 */
private fun DrawScope.drawSnow(snow: List<Particle>, t: Float, drift: Float, fade: Float) {
    val bokeh = SkyArt.bokeh
    val src = IntSize(bokeh.width, bokeh.height)
    snow.forEach { f ->
        val z = f.z // mostly small: z is squared when the flakes are made
        // HAND-TUNING: flake size (dp) from far to near, fall speed and sway.
        val r = density * lerp(0.7f, 4.2f, z)
        val speed = size.height * lerp(0.03f, 0.09f, z)
        val total = size.height + r * 6
        val y = ((f.y * total + t * speed) % total) - r * 3
        val sway = sin(t * lerp(0.5f, 1.0f, z) + f.phase) * density * lerp(5f, 18f, z)
        var x = (f.x * size.width + sway + t * drift * size.width * 0.04f * (0.3f + z)) % size.width
        if (x < 0) x += size.width
        when {
            // Most flakes: small soft specks, as falling snow mostly looks at a distance.
            z < 0.72f -> {
                val d = (r * 2).toInt().coerceAtLeast(2)
                drawImage(bokeh, IntOffset.Zero, src, IntOffset((x - r).toInt(), (y - r).toInt()), IntSize(d, d), alpha = (0.55f + 0.4f * z) * fade)
            }
            // The near ones show their real crystal shape, small and slowly turning; the very
            // nearest are slightly out of focus.
            else -> {
                val soft = z > 0.9f
                val img = (if (soft) SkyArt.softFlakes else SkyArt.flakes)[f.variant % 3]
                val sz = (r * 2.6f).toInt()
                val spin = t * lerp(12f, 30f, z) * (if (f.phase > 3.14f) 1f else -1f) + f.phase * 57f
                rotate(spin, Offset(x, y)) {
                    drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset((x - sz / 2).toInt(), (y - sz / 2).toInt()), IntSize(sz, sz),
                        alpha = (if (soft) 0.6f else 0.9f) * fade)
                }
            }
        }
    }
}

/** Draws six soft fog banks drifting slowly sideways around the horizon. */
private fun DrawScope.drawFog(t: Float, horizonY: Float) {
    val img = SkyArt.fog
    for (i in 0 until 6) {
        val w = size.width * (1.6f + 0.3f * (i % 3))
        val h = w * img.height / img.width
        val y = horizonY + size.height * (-0.12f + i * 0.07f) - h / 2
        val span = size.width + w
        val x = ((i * 0.37f * span + t * size.width * (0.008f + 0.005f * i)) % span) - w
        drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(x.toInt(), y.toInt()), IntSize(w.toInt(), h.toInt()),
            alpha = 0.2f + 0.05f * sin(t * 0.3f + i))
    }
}

/**
 * How bright the lightning flash is at time [t] (0 most of the time, a quick double flicker now and
 * then).
 */
private fun lightningFlash(t: Float): Float {
    val period = 6.8f
    val ph = t % period
    if (ph > 0.6f) return 0f
    return when {
        ph < 0.06f -> ph / 0.06f
        ph < 0.12f -> 0.35f
        ph < 0.18f -> 1f
        else -> 1f - (ph - 0.18f) / 0.42f
    }.coerceIn(0f, 1f)
}

/** Draws a lightning bolt and the sky flash while [flash] is above zero. */
private fun DrawScope.drawLightning(t: Float, flash: Float, horizonY: Float) {
    drawRect(Color(0xFFDDE6FF).copy(alpha = 0.16f * flash))
    val k = (t / 6.8f).toInt()
    val r = Random(k)
    val steps = 10
    val stepY = horizonY * 0.9f / steps
    /** One branching bolt segment from [start]: [n] jagged steps, with an occasional side branch. */
    fun bolt(start: Offset, n: Int, spread: Float, width: Float, alphaMul: Float, branch: Boolean) {
        val path = Path(); path.moveTo(start.x, start.y)
        var x = start.x; var y = start.y
        repeat(n) {
            x += (r.nextFloat() - 0.5f) * size.width * spread
            y += stepY * (0.7f + r.nextFloat() * 0.6f)
            path.lineTo(x, y)
            if (branch && r.nextFloat() < 0.22f) bolt(Offset(x, y), 3 + r.nextInt(3), spread * 1.3f, width * 0.55f, alphaMul * 0.6f, false)
        }
        drawPath(path, Color(0xFFBFD4FF).copy(alpha = 0.3f * flash * alphaMul), style = Stroke(width * 4f * density, cap = StrokeCap.Round))
        drawPath(path, Color.White.copy(alpha = 0.95f * flash * alphaMul), style = Stroke(width * density, cap = StrokeCap.Round))
    }
    clipRect(bottom = horizonY) { bolt(Offset(size.width * (0.2f + r.nextFloat() * 0.6f), size.height * 0.04f), steps, 0.08f, 2f, 1f, true) }
}
