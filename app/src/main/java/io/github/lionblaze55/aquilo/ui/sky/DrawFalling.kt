/*
 * Draws rain and snow for one frame.
 */
package io.github.lionblaze55.aquilo.ui.sky

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.sin

/**
 * One raindrop, snowflake or star: position (0..1), depth [z] (0 far, 1 near), a random
 * [phase] and which of the [variant] designs to use.
 */
internal class Particle(val x: Float, val y: Float, val z: Float, val phase: Float, val variant: Int)

/** Draws the falling rain: streaks at several depths, longer and wider up close, slanted by the wind. */
internal fun DrawScope.drawRain(rain: List<Particle>, t: Float, drift: Float, heavy: Boolean, fade: Float) {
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
            drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(x.toInt(), y.toInt()),
                IntSize(w.toInt().coerceAtLeast(1), len.toInt()),
                alpha = lerp(0.14f, 0.42f, z) * fade)
        }
    }
}

/**
 * Snow as you'd see it falling: lots of small soft specks at different depths, and closer up a
 * few small real snow crystals, turning as they fall.
 */
internal fun DrawScope.drawSnow(snow: List<Particle>, t: Float, drift: Float, fade: Float) {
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
                    drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset((x - sz / 2).toInt(), (y - sz / 2).toInt()),
                        IntSize(sz, sz),
                        alpha = (if (soft) 0.6f else 0.9f) * fade)
                }
            }
        }
    }
}
