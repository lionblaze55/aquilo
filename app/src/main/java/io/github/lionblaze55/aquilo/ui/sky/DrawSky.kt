/*
 * Draws the clouds, moon, stars, fog and lightning for one frame. "t" is the time in seconds.
 */
package io.github.lionblaze55.aquilo.ui.sky

import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * One cloud layer: a wide strip (two screens across) that repeats seamlessly, scrolled sideways
 * with the wind. Clouds move as one continuous sky, like real cloud cover, instead of separate
 * lumps sliding past.
 */
internal fun DrawScope.drawCloudLayer(img: ImageBitmap, t: Float, speed: Float, drift: Float, top: Float, height: Float, tint: ColorFilter,
    alpha: Float) {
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

/** The moon in the night sky, with a soft glow. Built once per size; [visibility] fades it in at dusk. */
internal class MoonArt(scope: CacheDrawScope, phase: Float, private val visibility: Float, horizonY: Float) {
    private val c = Offset(scope.size.width * 0.76f, horizonY * 0.2f)
    private val r = scope.size.width * 0.055f
    private val glow = Brush.radialGradient(listOf(Color(0xFFDDE6FF).copy(alpha = 0.22f * visibility), Color.Transparent), c, r * 4f)
    private val disc = MoonRender.disc(phase, 160)

    /** Draws it. */
    fun draw(d: DrawScope) = with(d) {
        drawCircle(glow, r * 4f, c)
        drawImage(disc, IntOffset.Zero, IntSize(disc.width, disc.height), IntOffset((c.x - r).toInt(), (c.y - r).toInt()),
            IntSize((r * 2).toInt(), (r * 2).toInt()),
            alpha = visibility.coerceIn(0f, 1f), filterQuality = FilterQuality.Medium)
    }
}

private val StarColors = listOf(Color.White, Color.White, Color(0xFFDDE7FF), Color(0xFFFFF1DA), Color(0xFFCFE0FF))

/** Draws the stars, twinkling when animated. [visibility] fades them in through dusk. */
internal fun DrawScope.drawStars(stars: List<Particle>, t: Float, visibility: Float, animated: Boolean) {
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
            drawImage(g, IntOffset.Zero, IntSize(g.width, g.height), IntOffset((p.x - gs / 2).toInt(), (p.y - gs / 2).toInt()),
                IntSize(gs, gs), alpha = a * 0.3f)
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
        drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.85f * a)), tail, head), tail, head,
            1.4f * density, StrokeCap.Round)
    }
}

/** Draws six soft fog banks drifting slowly sideways around the horizon. */
internal fun DrawScope.drawFog(t: Float, horizonY: Float) {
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
internal fun lightningFlash(t: Float): Float {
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
internal fun DrawScope.drawLightning(t: Float, flash: Float, horizonY: Float) {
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
