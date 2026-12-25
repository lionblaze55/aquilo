/*
 * Maths shared by the painted sky and the clouds: noise and blending.
 */
package io.github.lionblaze55.aquilo.ui.sky

import androidx.compose.ui.graphics.Color
import kotlin.math.floor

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
internal fun sstep(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** Linear blend from [a] to [b]. */
internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** Linear blend between two colours, alpha included. */
internal fun mix(a: Color, b: Color, t: Float) = Color(lerp(a.red, b.red, t), lerp(a.green, b.green, t), lerp(a.blue, b.blue, t),
    lerp(a.alpha, b.alpha, t))
