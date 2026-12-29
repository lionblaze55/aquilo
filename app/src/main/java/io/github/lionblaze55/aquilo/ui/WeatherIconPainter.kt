/*
 * The weather icons, drawn with Canvas paths (no image assets). Use IconCache (Components.kt)
 * to get them as bitmaps for anything drawn repeatedly.
 */
package io.github.lionblaze55.aquilo.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import io.github.lionblaze55.aquilo.data.IconKind
import io.github.lionblaze55.aquilo.ui.app.save
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the app's weather icons with plain android.graphics so the same artwork
 * renders in Compose, Glance widgets and notification icons. Icons are authored in a
 * 100×100 box.
 */
object WeatherIconPainter {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val cache = LruCache<String, Bitmap>(80)

    /** The icon as a bitmap of [px] pixels square. */
    fun bitmap(kind: IconKind, px: Int): Bitmap {
        val key = "${kind.name}-$px"
        cache.get(key)?.let { return it }
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), px.toFloat(), kind)
        cache.put(key, bmp)
        return bmp
    }

    /**
     * Draws an icon onto a canvas [size] pixels square. All shapes are drawn on a 100-unit grid and
     * scaled.
     */
    @Synchronized
    fun draw(c: Canvas, size: Float, kind: IconKind) {
        c.save()
        c.scale(size / 100f, size / 100f)
        when (kind) {
            IconKind.SUN -> sun(c, 50f, 50f, 21f, true)
            IconKind.MOON -> moon(c, 50f, 50f, 27f)
            IconKind.SUN_SMALL_CLOUD -> { sun(c, 42f, 40f, 20f, true); cloud(c, 64f, 66f, 48f, false) }
            IconKind.MOON_SMALL_CLOUD -> { moon(c, 42f, 40f, 24f); cloud(c, 64f, 66f, 48f, false) }
            IconKind.SUN_CLOUD -> { sun(c, 36f, 35f, 18f, true); cloud(c, 55f, 58f, 72f, false) }
            IconKind.MOON_CLOUD -> { moon(c, 36f, 33f, 21f); cloud(c, 55f, 58f, 72f, false) }
            IconKind.CLOUD -> cloud(c, 50f, 50f, 84f, false)
            IconKind.OVERCAST -> { cloud(c, 62f, 40f, 62f, true); cloud(c, 45f, 56f, 80f, false) }
            IconKind.FOG -> { cloud(c, 50f, 36f, 74f, false); fog(c) }
            IconKind.DRIZZLE -> { cloud(c, 50f, 40f, 80f, false); drops(c, 3, 10f) }
            IconKind.RAIN -> { cloud(c, 50f, 40f, 80f, false); drops(c, 3, 18f) }
            IconKind.HEAVY_RAIN -> { cloud(c, 50f, 40f, 80f, true); drops(c, 5, 22f) }
            IconKind.SHOWER_DAY -> { sun(c, 32f, 28f, 15f, true); cloud(c, 55f, 44f, 72f, false); drops(c, 3, 16f, 58f) }
            IconKind.SHOWER_NIGHT -> { moon(c, 32f, 26f, 18f); cloud(c, 55f, 44f, 72f, false); drops(c, 3, 16f, 58f) }
            IconKind.FREEZING_DRIZZLE -> { cloud(c, 50f, 36f, 76f, false); drops(c, 2, 9f, 60f); ice(c) }
            IconKind.FREEZING_RAIN -> { cloud(c, 50f, 36f, 76f, false); drops(c, 3, 13f, 58f); ice(c) }
            IconKind.RAIN_SOME_SNOW -> { cloud(c, 50f, 40f, 80f, false); drops(c, 2, 18f, xs = floatArrayOf(30f, 48f)); flake(c, 69f, 77f, 9f) }
            IconKind.SNOW_SOME_RAIN -> { cloud(c, 50f, 40f, 80f, false); drops(c, 1, 18f, xs = floatArrayOf(31f)); flake(c, 51f, 84f, 9f); flake(c, 71f, 73f, 9f) }
            IconKind.SNOW -> { cloud(c, 50f, 40f, 80f, false); flakes(c, 3) }
            IconKind.HEAVY_SNOW -> { cloud(c, 50f, 40f, 80f, true); flakes(c, 5) }
            IconKind.SNOW_SHOWER_DAY -> { sun(c, 32f, 28f, 15f, true); cloud(c, 55f, 44f, 72f, false); flakes(c, 3, 55f) }
            IconKind.SNOW_SHOWER_NIGHT -> { moon(c, 32f, 26f, 18f); cloud(c, 55f, 44f, 72f, false); flakes(c, 3, 55f) }
            IconKind.THUNDER -> { cloud(c, 50f, 40f, 80f, true); bolt(c, 50f, 56f) }
            IconKind.THUNDER_RAIN -> { cloud(c, 50f, 40f, 80f, true); drops(c, 2, 16f, xs = floatArrayOf(28f, 74f)); bolt(c, 50f, 56f) }
            IconKind.HAIL -> { cloud(c, 50f, 40f, 80f, true); hail(c); bolt(c, 52f, 56f) }
            IconKind.SUNRISE -> horizon(c, true)
            IconKind.SUNSET -> horizon(c, false)
        }
        c.restore()
    }

    /** A sun with an optional ring of rays. */
    private fun sun(c: Canvas, cx: Float, cy: Float, r: Float, rays: Boolean) {
        fill.color = -1; fill.shader = RadialGradient(cx, cy, r * 2.1f, intArrayOf(0x55FFC83D, 0x22FFB020, 0x00FFB020),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r * 2.1f, fill)
        if (rays) {
            stroke.shader = null
            stroke.color = 0xFFFFC23D.toInt()
            stroke.strokeWidth = r * 0.16f
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0 + 22.5)
                val r1 = r * 1.32f; val r2 = r * 1.62f
                c.drawLine(cx + (cos(a) * r1).toFloat(), cy + (sin(a) * r1).toFloat(), cx + (cos(a) * r2).toFloat(),
                    cy + (sin(a) * r2).toFloat(), stroke)
            }
        }
        fill.color = -1; fill.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, 0xFFFFE57A.toInt(), 0xFFFF9F1A.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, fill)
        fill.color = -1; fill.shader = RadialGradient(cx - r * 0.35f, cy - r * 0.4f, r * 0.7f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, fill)
        fill.shader = null
    }

    /** A crescent moon. */
    private fun moon(c: Canvas, cx: Float, cy: Float, r: Float) {
        val p = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        val cut = Path().apply { addCircle(cx + r * 0.58f, cy - r * 0.38f, r * 0.86f, Path.Direction.CW) }
        p.op(cut, Path.Op.DIFFERENCE)
        fill.color = -1; fill.shader = RadialGradient(cx, cy, r * 1.9f, intArrayOf(0x33FFF3C4, 0x00FFF3C4), null, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r * 1.9f, fill)
        fill.color = -1; fill.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, 0xFFFFF6CF.toInt(), 0xFFF2C94C.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(p, fill)
        fill.shader = null
    }

    /** The outline of one cloud, [w] wide, centred on ([cx], [cy]). */
    private fun cloudPath(cx: Float, cy: Float, w: Float): Path {
        val p = Path()
        p.addCircle(cx - w * 0.22f, cy + w * 0.03f, w * 0.19f, Path.Direction.CW)
        p.op(Path().apply { addCircle(cx + w * 0.03f, cy - w * 0.1f, w * 0.27f, Path.Direction.CW) }, Path.Op.UNION)
        p.op(Path().apply { addCircle(cx + w * 0.27f, cy + w * 0.05f, w * 0.17f, Path.Direction.CW) }, Path.Op.UNION)
        p.op(Path().apply {
            addRoundRect(RectF(cx - w * 0.41f, cy, cx + w * 0.44f, cy + w * 0.22f), w * 0.11f, w * 0.11f, Path.Direction.CW)
        }, Path.Op.UNION)
        return p
    }

    /** A cloud with soft shading; [dark] for storm and rain clouds. */
    private fun cloud(c: Canvas, cx: Float, cy: Float, w: Float, dark: Boolean) {
        val p = cloudPath(cx, cy, w)
        val top = cy - w * 0.37f; val bottom = cy + w * 0.22f
        // soft shadow
        c.save(); c.translate(0f, w * 0.035f)
        fill.shader = null; fill.color = 0x22000030
        c.drawPath(p, fill)
        c.restore()
        fill.color = -1; fill.shader = if (dark) LinearGradient(0f, top, 0f, bottom, 0xFFB7C1CE.toInt(), 0xFF7A8696.toInt(), Shader.TileMode.CLAMP)
        else LinearGradient(0f, top, 0f, bottom, 0xFFFFFFFF.toInt(), 0xFFD5DFEB.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(p, fill)
        fill.shader = null
    }

    /** [n] raindrops under a cloud, [len] long, at the given x positions or spread evenly. */
    private fun drops(c: Canvas, n: Int, len: Float, top: Float = 64f, xs: FloatArray? = null) {
        stroke.color = -1; stroke.shader = LinearGradient(0f, top, 0f, top + len + 8, 0xFF7CC4FF.toInt(), 0xFF2F86F0.toInt(), Shader.TileMode.CLAMP)
        stroke.strokeWidth = 5.2f
        val positions = xs ?: when (n) {
            2 -> floatArrayOf(38f, 62f)
            3 -> floatArrayOf(32f, 50f, 68f)
            else -> floatArrayOf(24f, 37f, 50f, 63f, 76f)
        }
        positions.forEachIndexed { i, x ->
            val y = top + if (n >= 5 && i % 2 == 1) 6f else 0f
            c.drawLine(x, y, x - len * 0.32f, y + len, stroke)
        }
        stroke.shader = null
    }

    /** One small six-armed snowflake. */
    private fun flake(c: Canvas, x: Float, y: Float, r: Float) {
        stroke.shader = null
        // A blue edge first and then the white flake, so it shows up on a white widget too.
        for ((color, width) in listOf(0xFF7DB4EE.toInt() to 0.72f, 0xFFFFFFFF.toInt() to 0.4f)) {
            stroke.color = color
            stroke.strokeWidth = r * width
            for (i in 0 until 3) {
                val a = Math.toRadians(i * 60.0 + 90)
                val dx = (cos(a) * r).toFloat(); val dy = (sin(a) * r).toFloat()
                c.drawLine(x - dx, y - dy, x + dx, y + dy, stroke)
            }
        }
        stroke.color = 0xFF9FD0FF.toInt(); stroke.strokeWidth = r * 0.18f
        c.drawCircle(x, y, r * 0.18f, stroke)
    }

    /** [n] snowflakes under a cloud. */
    private fun flakes(c: Canvas, n: Int, top: Float = 66f) {
        val pts = if (n == 3) listOf(32f to top + 4, 50f to top + 18, 68f to top + 4)
        else listOf(24f to top + 4, 50f to top + 4, 76f to top + 4, 37f to top + 20, 63f to top + 20)
        pts.forEach { (x, y) -> flake(c, x, y, 7.5f) }
    }

    /** A sheet of ice on the ground with icicles, for rain that freezes. */
    private fun ice(c: Canvas) {
        val p = Path().apply {
            addRoundRect(RectF(16f, 80f, 84f, 87f), 3.5f, 3.5f, Path.Direction.CW)
            listOf(26f to 97f, 42f to 93f, 58f to 98f, 74f to 94f).forEach { (x, tip) ->
                moveTo(x - 5f, 85f); lineTo(x + 5f, 85f); lineTo(x, tip); close()
            }
        }
        fill.color = -1; fill.shader = LinearGradient(0f, 80f, 0f, 98f, 0xFFD9F0FF.toInt(), 0xFF5BB0F5.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(p, fill)
        fill.shader = null
    }

    /** A lightning bolt. */
    private fun bolt(c: Canvas, x: Float, y: Float) {
        val p = Path().apply {
            moveTo(x + 4f, y); lineTo(x - 12f, y + 22f); lineTo(x - 1f, y + 22f)
            lineTo(x - 7f, y + 40f); lineTo(x + 14f, y + 14f); lineTo(x + 2f, y + 14f); lineTo(x + 9f, y); close()
        }
        fill.color = -1; fill.shader = LinearGradient(0f, y, 0f, y + 40f, 0xFFFFE066.toInt(), 0xFFFF9F1C.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(p, fill)
        fill.shader = null
    }

    /** Hail stones under a cloud. */
    private fun hail(c: Canvas) {
        fill.shader = null
        fill.color = 0xFFE6F3FF.toInt()
        listOf(28f to 70f, 72f to 72f, 36f to 88f, 66f to 90f).forEach { (x, y) -> c.drawCircle(x, y, 4.6f, fill) }
    }

    /** Fog lines. */
    private fun fog(c: Canvas) {
        stroke.shader = null
        stroke.color = 0xFFE3E9F0.toInt()
        stroke.strokeWidth = 5.5f
        c.drawLine(20f, 70f, 80f, 70f, stroke)
        c.drawLine(28f, 81f, 88f, 81f, stroke)
        c.drawLine(14f, 92f, 66f, 92f, stroke)
    }

    /** Sun on the horizon with an arrow, for sunrise or sunset. */
    private fun horizon(c: Canvas, rise: Boolean) {
        c.save()
        c.clipRect(0f, 0f, 100f, 66f)
        sun(c, 50f, 66f, 24f, true)
        c.restore()
        stroke.shader = null
        stroke.color = 0xFFFFFFFF.toInt(); stroke.strokeWidth = 4.5f
        c.drawLine(12f, 68f, 88f, 68f, stroke)
        val ay = 84f
        val dir = if (rise) -1 else 1
        val tip = ay + 8f * dir
        c.drawLine(50f, ay - 8f * dir, 50f, tip, stroke)
        c.drawLine(50f, tip, 43f, tip - 7f * dir, stroke)
        c.drawLine(50f, tip, 57f, tip - 7f * dir, stroke)
    }
}
