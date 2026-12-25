/*
 * The sun: a glow, rays and a disc.
 */
package io.github.lionblaze55.aquilo.ui.sky

import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.cos
import kotlin.math.sin

/** The sun's glow, rays and disc, built once per size and position and then just stamped each frame. */
internal class SunArt(scope: CacheDrawScope, x: Float, val alt: Float, horizonY: Float, strength: Float) {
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
        val coreC = mix(Color(0xFFFFFFFF), Color(0xFFFFE7C4), warm)
        val halo = mix(Color(0xFFFFFBEB), Color(0xFFFFB27A), warm)
        val below = if (alt < 0f) ((alt + 3f) / 3f).coerceIn(0f, 1f) else 1f
        k = below * strength
        bloomR = w * 0.75f; glowR = w * 0.2f; coreR = w * 0.056f
        bloom = Brush.radialGradient(listOf(halo.copy(alpha = 0.42f * k), halo.copy(alpha = 0.12f * k), Color.Transparent), c, bloomR)
        glow = Brush.radialGradient(listOf(coreC.copy(alpha = 0.85f * k), halo.copy(alpha = 0.3f * k), Color.Transparent), c, glowR)
        core = Brush.radialGradient(0f to coreC.copy(alpha = k), 0.6f to coreC.copy(alpha = k), 1f to coreC.copy(alpha = 0f), center = c,
            radius = coreR)
        if (strength > 0.5f && alt > 4f) {
            // All ten rays as one shape around the sun, faded by one radial gradient.
            rays = Path().apply {
                for (i in 0 until 10) {
                    val ang = Math.toRadians(i * 36.0 + (if (i % 2 == 0) 0.0 else 9.0))
                    val len = w * (if (i % 2 == 0) 0.4f else 0.24f)
                    val wd = w * 0.006f
                    val dx = sin(ang).toFloat(); val dy = cos(ang).toFloat()
                    moveTo(c.x - dy * wd, c.y + dx * wd); lineTo(c.x + dx * len, c.y + dy * len); lineTo(c.x + dy * wd, c.y - dx * wd); close()
                }
            }
            rayBrush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.1f * k), Color.White.copy(alpha = 0.03f * k),
                Color.Transparent), c, w * 0.4f)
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
