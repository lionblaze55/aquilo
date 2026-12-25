/*
 * Draws map tiles on a canvas.
 */
package io.github.lionblaze55.aquilo.ui.radar

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.roundToInt

/**
 * Draws tiles from [store]. One that isn't loaded yet is filled in with a sharper or rougher one
 * that is, so moving the map doesn't leave holes.
 */
internal class TilePainter(private val store: TileStore) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = Rect()
    private val src = Rect()

    /** Draws [layers], bottom first, for view [v]. */
    fun draw(canvas: Canvas, v: TileView, layers: List<TileLayer>) = layers.forEach { l ->
        paint.alpha = (l.alpha * 255).roundToInt()
        v.tiles(v.zoomFor(l.minZ, l.maxZ)).forEach { t -> l.sourcesFor(t).forEach { s -> drawTile(canvas, v, s, t) } }
    }

    /** Draws one tile, or the best stand-in for it. */
    private fun drawTile(canvas: Canvas, v: TileView, s: TileSource, t: TilePos) {
        store.peek(s.key(t))?.let { tile -> tile.bitmap?.let { v.rect(t, dst); canvas.drawBitmap(it, null, dst, paint) }; return }
        // The four sharper tiles inside it, left from being zoomed in.
        val children = if (t.z < s.maxZ) (0..3).map { TilePos(t.z + 1, t.x * 2 + (it and 1), t.y * 2 + (it shr 1)) } else emptyList()
        val loaded = children.mapNotNull { c -> store.peek(s.key(c))?.let { c to it } }
        if (loaded.size < 4) {
            // Part of a rougher tile around it.
            for (up in 1..(t.z - s.minZ)) {
                val parent = store.peek(s.key(TilePos(t.z - up, t.x shr up, t.y shr up))) ?: continue
                val b = parent.bitmap ?: return
                val n = 1 shl up
                val pw = b.width / n; val ph = b.height / n
                if (pw < 1 || ph < 1) return
                val sx = (t.x and (n - 1)) * pw; val sy = (t.y and (n - 1)) * ph
                src.set(sx, sy, sx + pw, sy + ph)
                v.rect(t, dst); canvas.drawBitmap(b, src, dst, paint)
                return
            }
        }
        loaded.forEach { (c, tile) -> tile.bitmap?.let { v.rect(c, dst); canvas.drawBitmap(it, null, dst, paint) } }
    }
}
