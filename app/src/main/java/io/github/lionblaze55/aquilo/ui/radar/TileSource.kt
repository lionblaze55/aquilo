/*
 * A set of map tiles (one radar frame, one satellite, the base map) and layers made from them.
 */
package io.github.lionblaze55.aquilo.ui.radar

import kotlin.math.abs
import kotlinx.coroutines.flow.first

/**
 * One set of tiles. [id] names it in the caches. [ttlMs] is how long a tile stays current: older
 * ones are still shown while a new copy downloads. [satelliteLon] is where a weather satellite sits
 * above the equator, used to pick the best one for each tile.
 */
internal class TileSource(
    val id: String, val minZ: Int, val maxZ: Int, val ttlMs: Long = Long.MAX_VALUE, val satelliteLon: Double? = null,
    val url: (z: Int, x: Int, y: Int) -> String,
) {
    /** This source's cache key for a tile. */
    fun key(t: TilePos) = "$id/${t.z}/${t.wrappedX}/${t.y}"
}

/** Sources drawn as one layer with [alpha] (0..1). All must have the same zoom limits. */
internal class TileLayer(val sources: List<TileSource>, val alpha: Float = 1f) {
    constructor(source: TileSource, alpha: Float = 1f) : this(listOf(source), alpha)

    val minZ get() = sources.first().minZ
    val maxZ get() = sources.first().maxZ

    /**
     * The sources to draw for a tile, bottom first. A satellite sees the edge of its view at a
     * steep, stretched angle, so each tile uses the satellite closest to it. Zoomed far out, one
     * tile spans several satellites' views and they are layered with the closest on top.
     */
    fun sourcesFor(t: TilePos): List<TileSource> {
        if (sources.size == 1) return sources
        val width = 360.0 / (1 shl t.z)
        val lon = -180 + (t.wrappedX + 0.5) * width
        /** Degrees between the tile's middle and the point under a satellite. */
        fun away(s: TileSource): Double { val d = abs(lon - (s.satelliteLon ?: lon)) % 360; return minOf(d, 360 - d) }
        val inView = sources.filter { away(it) <= SATELLITE_REACH + width / 2 }.sortedByDescending { away(it) }
        return if (t.z >= 4) inView.takeLast(1) else inView
    }

    private companion object {
        /** How far from its own longitude a weather satellite gives a usable picture, in degrees. */
        const val SATELLITE_REACH = 75.0
    }
}
