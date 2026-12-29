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

    // Everything that falls sits on the same grid under the same cloud, so the icons look like one set:
    // three columns and two rows. Heavy rain and snow have five, closer together. To add an icon, use rainCloud() or
    // showerCloud() and put drops and flakes on these.
    private const val LEFT = 30f
    private const val MIDDLE = 50f
    private const val RIGHT = 70f
    private const val HIGH = 72f
    private const val LOW = 86f
    /** How thick drops and other lines are. */
    private const val LINE = 5.2f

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
            IconKind.SUN_SMALL_CLOUD -> { sun(c, 42f, 43f, 20f, true); cloud(c, 64f, 69f, 48f, false) }
            IconKind.MOON_SMALL_CLOUD -> { moon(c, 42f, 43f, 24f); cloud(c, 64f, 69f, 48f, false) }
            IconKind.SUN_CLOUD -> { sun(c, 36f, 39f, 18f, true); cloud(c, 55f, 62f, 72f, false) }
            IconKind.MOON_CLOUD -> { moon(c, 36f, 39f, 21f); cloud(c, 55f, 62f, 72f, false) }
            IconKind.CLOUD -> cloud(c, 50f, 56f, 80f, false)
            IconKind.OVERCAST -> { cloud(c, 64f, 44f, 60f, true); cloud(c, 46f, 60f, 78f, false) }
            IconKind.FOG -> { rainCloud(c); fog(c) }
            IconKind.DRIZZLE -> { rainCloud(c); drops(c, 9f, LEFT, MIDDLE, RIGHT) }
            IconKind.RAIN -> { rainCloud(c); drops(c, 17f, LEFT, MIDDLE, RIGHT) }
            IconKind.HEAVY_RAIN -> { rainCloud(c, dark = true); drops(c, 19f, 26f, MIDDLE, 74f); drops(c, 19f, 38f, 62f, y = 79f) }
            IconKind.SHOWER_DAY -> { sun(c, 31f, 27f, 15f, true); showerCloud(c); shiftedRight(c) { drops(c, 17f, LEFT, MIDDLE, RIGHT) } }
            IconKind.SHOWER_NIGHT -> { moon(c, 30f, 25f, 19f); showerCloud(c); shiftedRight(c) { drops(c, 17f, LEFT, MIDDLE, RIGHT) } }
            IconKind.FREEZING_DRIZZLE -> { rainCloud(c); drops(c, 7f, LEFT, MIDDLE, RIGHT, y = 68f); ice(c) }
            IconKind.FREEZING_RAIN -> { rainCloud(c); drops(c, 13f, LEFT, MIDDLE, RIGHT, y = 68f); ice(c) }
            IconKind.RAIN_SOME_SNOW -> { rainCloud(c); drops(c, 17f, LEFT, MIDDLE); flake(c, RIGHT, HIGH) }
            IconKind.SNOW_SOME_RAIN -> { rainCloud(c); drops(c, 17f, LEFT); flake(c, MIDDLE, LOW); flake(c, RIGHT, HIGH) }
            IconKind.SNOW -> { rainCloud(c); flakes(c) }
            IconKind.HEAVY_SNOW -> { rainCloud(c, dark = true); flakes(c, heavy = true) }
            IconKind.SNOW_SHOWER_DAY -> { sun(c, 31f, 27f, 15f, true); showerCloud(c); shiftedRight(c) { flakes(c) } }
            IconKind.SNOW_SHOWER_NIGHT -> { moon(c, 30f, 25f, 19f); showerCloud(c); shiftedRight(c) { flakes(c) } }
            IconKind.THUNDER -> { rainCloud(c, dark = true); bolt(c, 50f, 54f) }
            IconKind.THUNDER_RAIN -> { rainCloud(c, dark = true); drops(c, 17f, 27f, 73f); bolt(c, 50f, 54f) }
            IconKind.HAIL -> { rainCloud(c, dark = true); hail(c); bolt(c, 50f, 54f) }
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

    /** The cloud of every icon with rain or snow. */
    private fun rainCloud(c: Canvas, dark: Boolean = false) = cloud(c, 50f, 38f, 78f, dark)

    /** The smaller cloud with a sun or moon behind it. Its bottom is as high as that of [rainCloud]. */
    private fun showerCloud(c: Canvas) = cloud(c, 55f, 39.3f, 72f, false)

    /** Moves the grid to the middle of [showerCloud]. */
    private inline fun shiftedRight(c: Canvas, draw: () -> Unit) { c.save(); c.translate(5f, 0f); draw(); c.restore() }

    /** Raindrops, [len] long, with their middle on each of the [columns] at height [y]. */
    private fun drops(c: Canvas, len: Float, vararg columns: Float, y: Float = HIGH) {
        val top = y - len / 2; val lean = len * 0.16f
        stroke.color = -1; stroke.shader = LinearGradient(0f, top, 0f, top + len, 0xFF7CC4FF.toInt(), 0xFF2F86F0.toInt(), Shader.TileMode.CLAMP)
        stroke.strokeWidth = LINE
        columns.forEach { x -> c.drawLine(x + lean, top, x - lean, top + len, stroke) }
        stroke.shader = null
    }

    /** One small six-armed snowflake. */
    private fun flake(c: Canvas, x: Float, y: Float) {
        val r = 7.7f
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

    /** Three snowflakes, or five when it's [heavy]. */
    private fun flakes(c: Canvas, heavy: Boolean = false) {
        if (heavy) {
            listOf(26f, MIDDLE, 74f).forEach { flake(c, it, 70f) }
            listOf(38f, 62f).forEach { flake(c, it, 88f) }
        } else { flake(c, LEFT, HIGH); flake(c, MIDDLE, LOW); flake(c, RIGHT, HIGH) }
    }

    /** A sheet of ice on the ground with icicles, for rain that freezes. */
    private fun ice(c: Canvas) {
        val p = Path().apply {
            addRoundRect(RectF(18f, 80f, 82f, 86f), 3f, 3f, Path.Direction.CW)
            listOf(LEFT to 96f, 43f to 92f, 57f to 97f, RIGHT to 93f).forEach { (x, tip) ->
                moveTo(x - 5f, 84f); lineTo(x + 5f, 84f); lineTo(x, tip); close()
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

    /** Hail stones on both sides of a bolt, with a blue edge like the snowflakes. */
    private fun hail(c: Canvas) {
        fill.shader = null
        listOf(27f to HIGH - 3f, 73f to HIGH - 3f, 32f to LOW, 70f to LOW).forEach { (x, y) ->
            fill.color = 0xFF7DB4EE.toInt(); c.drawCircle(x, y, 5.6f, fill)
            fill.color = 0xFFFFFFFF.toInt(); c.drawCircle(x, y, 4.4f, fill)
        }
    }

    /** Fog lines, as wide as the cloud above them. */
    private fun fog(c: Canvas) {
        stroke.shader = null
        stroke.color = 0xFFDCE5EF.toInt()
        stroke.strokeWidth = LINE
        c.drawLine(21f, 67f, 73f, 67f, stroke)
        c.drawLine(29f, 78f, 81f, 78f, stroke)
        c.drawLine(21f, 89f, 65f, 89f, stroke)
    }

    /** Sun on the horizon with an arrow, for sunrise or sunset. */
    private fun horizon(c: Canvas, rise: Boolean) {
        c.save()
        c.clipRect(0f, 0f, 100f, 66f)
        sun(c, 50f, 66f, 24f, true)
        c.restore()
        stroke.shader = null
        stroke.color = 0xFFFFFFFF.toInt(); stroke.strokeWidth = LINE
        c.drawLine(12f, 68f, 88f, 68f, stroke)
        val ay = 84f
        val dir = if (rise) -1 else 1
        val tip = ay + 8f * dir
        c.drawLine(50f, ay - 8f * dir, 50f, tip, stroke)
        c.drawLine(50f, tip, 43f, tip - 7f * dir, stroke)
        c.drawLine(50f, tip, 57f, tip - 7f * dir, stroke)
    }
}
