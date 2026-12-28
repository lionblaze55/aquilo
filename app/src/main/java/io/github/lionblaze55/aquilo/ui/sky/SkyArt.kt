/*
 * Pictures the moving sky is made of: cloud layers, snowflakes, a raindrop, fog and a soft dot.
 */
package io.github.lionblaze55.aquilo.ui.sky

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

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
            val m = Matrix().apply { setRotate(i * 60f, c0, c0) }
            val a = android.graphics.Path()
            a.moveTo(c0, c0); a.lineTo(c0, c0 - arm)
            val branches = when (design) { 0 -> listOf(0.35f to 0.26f, 0.55f to 0.22f,
                0.75f to 0.14f); 1 -> listOf(0.5f to 0.18f); else -> listOf(0.62f to 0.2f) }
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
                    val x = cx + r * cos(ang).toFloat(); val y = cy + r * sin(ang).toFloat()
                    if (k == 0) h.moveTo(x, y) else h.lineTo(x, y)
                }
                h.close(); c.drawPath(h, p)
            }
            hex(c0, c0, n * 0.09f)
            for (i in 0 until 6) {
                val ang = Math.toRadians(-90.0 + i * 60.0)
                hex(c0 + arm * cos(ang).toFloat(), c0 + arm * sin(ang).toFloat(), n * 0.045f)
            }
        } else c.drawCircle(c0, c0, stroke * 1.3f, p)
        return bmp
    }

    /** Noise that repeats every [period] cells across, so a cloud layer tiles without a seam. */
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
        val cells = if (far) 11 else 6
        val threshold = if (far) 0.54f else 0.52f
        val pixels = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val across = x.toFloat() / w; val down = (y + 0.5f) / h
            // 0 at the top and bottom of the strip, 1 in the middle, so clouds never get cut off.
            val room = sstep(0f, 0.3f, down) * sstep(1f, 0.62f, down)
            if (room <= 0f) continue
            val noiseX = across * cells; val noiseY = down * cells * 1.1f + seed * 3.1f
            val noise = pfbm(noiseX, noiseY, cells, seed, 5)
            val thickness = noise - (1f - room) * 0.3f
            val alpha = sstep(threshold, threshold + 0.17f, thickness)
            if (alpha <= 0.003f) continue
            // Light comes from above. Where it's thinner just above this point, this is a lit top edge.
            val above = pfbm(noiseX, noiseY - 0.3f, cells, seed, 5)
            val topLight = (0.75f - (noise - above) * 2.2f).coerceIn(0f, 1f)
            val lit = topLight * 0.75f + 0.25f * (1f - ((thickness - threshold) * 2.5f).coerceIn(0f, 1f))
            val underside = 1f - 0.12f * sstep(0.5f, 0.95f, down)
            // The shaded parts are slightly blue, the lit parts white.
            val r = ((0.64f + 0.36f * lit) * underside).coerceIn(0f, 1f)
            val g = ((0.67f + 0.33f * lit) * underside).coerceIn(0f, 1f)
            val b = ((0.73f + 0.27f * lit) * underside).coerceIn(0f, 1f)
            pixels[y * w + x] = ((alpha * 255f).toInt() shl 24) or ((r * 255f).toInt() shl 16) or ((g * 255f).toInt() shl 8) or (b * 255f).toInt()
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** A soft horizontal haze band, stretched across the screen for fog. */
    private fun fogBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(1000, 200, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; maskFilter = BlurMaskFilter(30f,
            BlurMaskFilter.Blur.NORMAL) }
        c.drawRoundRect(RectF(60f, 70f, 940f, 130f), 30f, 30f, p)
        p.alpha = 150
        c.drawRoundRect(RectF(240f, 40f, 700f, 90f), 25f, 25f, p)
        return bmp
    }

    /** A soft round dot with a bright centre: star glints, falling snow and bokeh. */
    private fun bokehBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(32f, 32f, 32f, intArrayOf(0xFFFFFFFF.toInt(), 0xAAFFFFFF.toInt(), 0x00FFFFFF),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
        android.graphics.Canvas(bmp).drawCircle(32f, 32f, 32f, p)
        return bmp
    }

    /** A thin vertical streak that fades at both ends: one raindrop. */
    private fun streakBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(4, 160, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, 160f, intArrayOf(0x00FFFFFF, 0x88FFFFFF.toInt(), 0xEEFFFFFF.toInt()),
                floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        }
        android.graphics.Canvas(bmp).drawRoundRect(RectF(0f, 0f, 4f, 160f), 2f, 2f, p)
        return bmp
    }
}
