/*
 * Draws the moon.
 */
package io.github.lionblaze55.aquilo.ui.sky

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.aquilo.data.Astronomy
import kotlin.math.abs
import kotlin.math.cos

/** How much it's daytime at a place (0 = night, 1 = day), from the sun's altitude; blends through twilight. */
fun moonDaylight(ms: Long, lat: Double, lon: Double): Float {
    val alt = Astronomy.sunAltitude(ms, lat, lon).toFloat()
    val t = ((alt + 6f) / 9f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * The moon, lit for the phase, with a soft halo. [daylight] (0..1) blends from the night look
 * (dark backing, earthshine, warm halo) to the daytime look, where the unlit part disappears into
 * the blue and the lit part is pale and slightly see-through, as it is outside.
 */
fun DrawScope.drawRealMoon(phase: Float, c: Offset, r: Float, glow: Float = 1f, tilt: Float = 0f, quick: Boolean = false, daylight: Float = 0f) {
    val night = 1f - daylight
    val illum = (1 - cos(2 * Math.PI * phase).toFloat()) / 2f
    if (night > 0.01f) {
        val haloR = r * 2.6f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6DC).copy(alpha = 0.22f * glow * (0.3f + 0.7f * illum) * night), Color(0x14FFF6DC).copy(alpha = 0.08f * night), Color.Transparent), c, haloR), haloR, c)
        // At night the Moon blocks the stars behind it; earthshine keeps the dark side faintly visible.
        drawCircle(Color(0xFF0A0E19).copy(alpha = 0.92f * night), r - 1f, c)
    }
    if (daylight > 0.01f) {
        // By day only a faint brightening around the lit part.
        val haloR = r * 1.5f
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f * daylight * illum), Color.Transparent), c, haloR), haloR, c)
    }
    // The moon is rendered at one of three fixed sizes and scaled to fit. Any size in between
    // would mean a new render (and a new sphere) for every pixel the moon grows or shrinks, which
    // stutters when the layout animates. While it sweeps through the phases it's relit every
    // frame, so it uses the small copy then and full detail once it settles.
    val need = (r * 2).toInt()
    val px = when {
        quick || need <= 160 -> if (need <= 128) 128 else 256
        need <= 300 -> 256
        else -> 512
    }
    rotate(tilt, c) {
        val dst = IntSize((r * 2).toInt(), (r * 2).toInt())
        val at = IntOffset((c.x - r).toInt(), (c.y - r).toInt())
        if (night > 0.01f) {
            val tex = MoonRender.disc(phase, px)
            drawImage(tex, IntOffset.Zero, IntSize(tex.width, tex.height), at, dst, alpha = night, filterQuality = FilterQuality.Medium)
        }
        if (daylight > 0.01f) {
            val tex = MoonRender.disc(phase, px, day = true)
            drawImage(tex, IntOffset.Zero, IntSize(tex.width, tex.height), at, dst, alpha = 0.88f * daylight, filterQuality = FilterQuality.Medium)
        }
    }
}
