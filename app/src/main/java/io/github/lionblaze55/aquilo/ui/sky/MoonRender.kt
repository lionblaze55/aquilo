/*
 * Draws the moon from a real lunar map (assets/moon_map.jpg, CC BY 4.0) on a lit sphere. The
 * sphere and texture lookup are built once per size; each new phase only re-runs the lighting.
 * Results are cached, so drawing the same phase again is just a bitmap.
 */
package io.github.lionblaze55.aquilo.ui.sky

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.lionblaze55.aquilo.AquiloApp
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * An almost-real Moon in the app's painted style: a lunar map (Solar System Scope, CC BY 4.0) wrapped on a
 * sphere, softened, and lit for the phase with Lommel–Seeliger reflectance (evenly bright at full,
 * a soft terminator) and faint earthshine on a translucent night side. Rendered once per size and
 * phase on the CPU, so every phone gets the same look.
 */
internal object MoonRender {
    /** The decoded moon texture: pixels and size. */
    private class Map(val px: IntArray, val w: Int, val h: Int)

    private val map: Map? by lazy {
        runCatching {
            // Quarter resolution: softer detail suits the painted look.
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp = AquiloApp.instance.assets.open("moon_map.jpg").use { BitmapFactory.decodeStream(it, null, opts) }!!
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            Map(px, bmp.width, bmp.height)
        }.getOrNull()
    }

    /** Decode the lunar map ahead of time, off the main thread. */
    fun warm() { map }

    private val cache = LruCache<Long, ImageBitmap>(80)

    /**
     * The disc for [phase] (0 new → 0.5 full → 1 new), [size] pixels square.
     *
     * [day] gives the moon as seen in daylight: the unlit part is fully transparent (the blue sky
     * shows through, as it does outside), there's no earthshine, and the lit part is paler and
     * softer, washed out by the bright sky.
     */
    fun disc(phase: Float, size: Int, day: Boolean = false): ImageBitmap {
        val ph = ((phase % 1f) + 1f) % 1f
        // A number, not a string: this is looked up every frame when the moon is in the sky.
        val key = ((ph * 400).roundToInt().toLong() * 100_000L + size) * 2 + (if (day) 1 else 0)
        cache.get(key)?.let { return it }
        val img = render(ph, size, day).asImageBitmap()
        cache.put(key, img)
        return img
    }

    /** Smoothstep from [a] to [b]. */
    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    /**
     * Everything about the disc that doesn't depend on the phase, worked out once per size. For every
     * pixel: which way the surface faces ([nx] to the right, [nz] towards us), how much of the pixel is
     * moon ([edge], for a smooth outline) and how bright the ground is there ([albedo]).
     */
    private class Sphere(val nx: FloatArray, val nz: FloatArray, val edge: FloatArray, val albedo: FloatArray)

    private val spheres = LruCache<Int, Sphere>(6)

    /**
     * The parts of the moon render that don't depend on the phase, for an [n]-pixel disc: surface
     * normals, the soft edge and the texture's brightness. Built once per size and cached.
     */
    private fun sphere(n: Int): Sphere {
        spheres.get(n)?.let { return it }
        val m = map
        val nxA = FloatArray(n * n); val nzA = FloatArray(n * n); val edgeA = FloatArray(n * n); val alb = FloatArray(n * n)
        val rad = n / 2f
        for (j in 0 until n) for (i in 0 until n) {
            // Where the pixel is on the disc: -1..1 both ways, with 0 in the middle.
            val x = (i + 0.5f - rad) / rad
            val y = (j + 0.5f - rad) / rad
            val r = sqrt(x * x + y * y)
            val edge = smooth(1f, 1f - 1.6f / rad, r)
            if (edge <= 0f) continue
            val k = 1f / max(r, 1f)
            val qx = x * k; val qy = y * k
            val nz = sqrt(max(1f - qx * qx - qy * qy, 0f))
            val nx = qx; val ny = -qy
            var lum = 0.6f // plain grey, if the map can't be read
            if (m != null) {
                // The place on the map that faces us here, from its longitude and latitude.
                val lon = atan2(nx, nz)
                val lat = asin(ny.coerceIn(-1f, 1f))
                var u = 0.5f + lon / (2f * PI.toFloat()); u -= floor(u)
                val v = (0.5f - lat / PI.toFloat()).coerceIn(0f, 0.9999f)
                // Bilinear sampling keeps the surface smooth rather than crunchy.
                val fx = u * m.w - 0.5f; val fy = v * m.h - 0.5f
                val x0 = floor(fx).toInt(); val y0 = floor(fy).toInt()
                val ax = fx - x0; val ay = fy - y0
                /** How bright the map is at one of its pixels. */
                fun l(xx: Int, yy: Int): Float {
                    val p = m.px[yy.coerceIn(0, m.h - 1) * m.w + ((xx % m.w) + m.w) % m.w]
                    return (((p shr 16) and 255) * 0.299f + ((p shr 8) and 255) * 0.587f + (p and 255) * 0.114f) / 255f
                }
                val a0 = l(x0, y0) + (l(x0 + 1, y0) - l(x0, y0)) * ax
                val b0 = l(x0, y0 + 1) + (l(x0 + 1, y0 + 1) - l(x0, y0 + 1)) * ax
                lum = a0 + (b0 - a0) * ay
            }
            val idx = j * n + i
            nxA[idx] = nx; nzA[idx] = nz; edgeA[idx] = edge
            // Painted look: gentle contrast, a little lifted.
            alb[idx] = (lum - 0.42f) * 0.78f + 0.56f
        }
        return Sphere(nxA, nzA, edgeA, alb).also { spheres.put(n, it) }
    }

    /**
     * Lights the cached sphere for a phase: Lommel–Seeliger shading with a soft terminator, plus
     * earthshine on the dark side at night. [day] gives the pale daytime look.
     */
    private fun render(phase: Float, n: Int, day: Boolean): Bitmap {
        val sp = sphere(n)
        val out = IntArray(n * n)
        val angle = 2f * PI.toFloat() * phase
        val lightX = sin(angle); val lightZ = -cos(angle) // where the sunlight comes from
        val litPart = 0.5f * (1f - cos(angle))
        // Light from the Earth on the dark side. The thinner the moon, the more of it.
        val es = if (day) 0f else 0.12f * (1f - litPart)
        for (idx in 0 until n * n) {
            val edge = sp.edge[idx]
            if (edge <= 0f) continue
            // By day the bright sky lifts the dark maria and flattens the contrast.
            val soft = if (day) sp.albedo[idx] * 0.55f + 0.42f else sp.albedo[idx]
            // How directly the sun shines on this spot: 1 is straight from above, below 0 is night.
            val sun = sp.nx[idx] * lightX + sp.nz[idx] * lightZ
            val sunlit = max(sun, 0f)
            // Lommel-Seeliger: moon dust scatters light back, so a full moon is evenly bright to its edge.
            val dusty = sunlit / (sunlit + sp.nz[idx] + 0.02f)
            val shade = (dusty * 2.1f + (sunlit - dusty * 2.1f) * 0.22f) * smooth(-0.08f, 0.16f, sun)
            // Faintly warm on the lit side, cool earthshine on the night side.
            val cr: Float; val cg: Float; val cb: Float; val body: Float
            if (day) {
                // By day the terminator fades into the sky instead of darkening: the falloff goes
                // into transparency, and the colour stays pale and slightly cool.
                val lit = (shade * 1.8f).coerceIn(0f, 1f)
                val v = soft * (0.62f + 0.38f * lit)
                cr = (v * 0.97f).coerceIn(0f, 1f); cg = v.coerceIn(0f, 1f); cb = (v * 1.03f).coerceIn(0f, 1f)
                body = edge * lit
            } else {
                cr = (soft * (shade * 1.04f + es * 0.72f)).coerceIn(0f, 1f)
                cg = (soft * (shade * 1.0f + es * 0.84f)).coerceIn(0f, 1f)
                cb = (soft * (shade * 0.9f + es)).coerceIn(0f, 1f)
                // The night side lets the sky show through a little, like the real Moon.
                body = edge * (shade * 4f + 0.2f).coerceIn(0f, 1f)
            }
            val a = (body * 255f).roundToInt()
            out[idx] = (a shl 24) or ((cr * 255f).roundToInt() shl 16) or ((cg * 255f).roundToInt() shl 8) or (cb * 255f).roundToInt()
        }
        return Bitmap.createBitmap(out, n, n, Bitmap.Config.ARGB_8888)
    }
}
