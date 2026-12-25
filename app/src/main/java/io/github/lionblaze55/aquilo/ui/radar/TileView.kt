/*
 * Which part of the world is on screen, which tiles that needs and where each one lands.
 *
 * Map tiles are square pictures in a grid. At zoom 0 one tile shows the whole world. Every zoom
 * step splits each tile into four.
 */
package io.github.lionblaze55.aquilo.ui.radar

import android.graphics.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

/** A tile's place in the grid. [x] counts on past the date line; [wrappedX] is the real column. */
internal data class TilePos(val z: Int, val x: Int, val y: Int) {
    val wrappedX: Int get() = Math.floorMod(x, 1 shl z)
}

/**
 * The part of the world on screen. [cx] and [cy] are the centre in web-map coordinates (0..1 across
 * the world, y down), [world] is the whole world's width in pixels and [w] × [h] the screen.
 */
internal data class TileView(val cx: Double, val cy: Double, val world: Double, val w: Int, val h: Int, val tileSize: Int) {
    /** The tile zoom that suits this view, within a source's limits. */
    fun zoomFor(minZ: Int, maxZ: Int): Int = floor(ln(world / tileSize) / ln(2.0) + 1e-6).toInt().coerceIn(minZ, maxZ)

    /** Tiles at zoom [z] that touch the screen, plus [margin] extra on each side, centre first. */
    fun tiles(z: Int, margin: Int = 0): List<TilePos> {
        val n = 1 shl z
        val halfW = w / 2.0 / world; val halfH = h / 2.0 / world
        val x0 = floor((cx - halfW) * n).toInt() - margin; val x1 = floor((cx + halfW) * n).toInt() + margin
        val y0 = (floor((cy - halfH) * n).toInt() - margin).coerceIn(0, n - 1); val y1 = (floor((cy + halfH) * n).toInt() + margin).coerceIn(0, n - 1)
        val midX = cx * n - 0.5; val midY = cy * n - 0.5
        return (y0..y1).flatMap { y -> (x0..x1).map { x -> TilePos(z, x, y) } }
            .sortedBy { abs(it.x - midX) + abs(it.y - midY) }
    }

    /** Where a tile goes on screen. Neighbours share rounded edges, so there are no seams. */
    fun rect(t: TilePos, out: Rect) {
        val n = (1 shl t.z).toDouble()
        out.set(screenX(t.x / n).roundToInt(), screenY(t.y / n).roundToInt(), screenX((t.x + 1) / n).roundToInt(),
            screenY((t.y + 1) / n).roundToInt())
    }

    /** A web-map x (0..1) as a screen position. */
    fun screenX(x: Double) = (w / 2.0 + (x - cx) * world).toFloat()
    /** A web-map y (0..1) as a screen position. */
    fun screenY(y: Double) = (h / 2.0 + (y - cy) * world).toFloat()
}

/** A longitude in web-map coordinates (0..1 across the world). */
internal fun webX(lon: Double): Double = (lon + 180) / 360

/** A latitude in web-map coordinates (0 at the top of the map, 1 at the bottom). */
internal fun webY(lat: Double): Double = (1 - asinh(tan(lat * PI / 180)) / PI) / 2
