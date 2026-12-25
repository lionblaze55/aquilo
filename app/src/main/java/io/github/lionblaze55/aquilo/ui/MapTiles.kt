/*
 * Map tiles for the radar and satellite map: which tiles the screen needs, downloading them, and
 * drawing them.
 *
 *   TileView     what part of the world is on screen, and where each tile lands
 *   TileSource   one set of tiles (a radar frame, a satellite, the base map)
 *   TileLayer    one or more sources drawn as a single layer
 *   TileStore    downloads tiles in order of importance and keeps them in memory and on disk
 *   TileOverlay  draws the layers on osmdroid's map
 *
 * osmdroid itself only handles the gestures and the marker. Its own tile overlays need a thread
 * pool each and never redraw the map when an extra layer's tile arrives, which left holes in the
 * radar until the map was touched.
 */
package io.github.lionblaze55.aquilo.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.LruCache
import io.github.lionblaze55.aquilo.data.services.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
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
        out.set(px(t.x / n), py(t.y / n), px((t.x + 1) / n), py((t.y + 1) / n))
    }

    /** A web-map x (0..1) as a screen position. */
    private fun px(x: Double) = (w / 2.0 + (x - cx) * world).roundToInt()
    /** A web-map y (0..1) as a screen position. */
    private fun py(y: Double) = (h / 2.0 + (y - cy) * world).roundToInt()

    companion object {
        /** The view for a centre in degrees. */
        fun of(lat: Double, lon: Double, world: Double, w: Int, h: Int, tileSize: Int) =
            TileView((lon + 180) / 360, (1 - asinh(tan(lat * PI / 180)) / PI) / 2, world, w, h, tileSize)
    }
}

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

/** A tile to download. [must] is false for ones only fetched ahead of time. */
internal class TileWant(val source: TileSource, val pos: TilePos, val must: Boolean) { val key = source.key(pos) }

/**
 * Everything worth downloading for a view, most important first: a rough low-zoom picture, what's
 * on screen, a ring just outside it, then the [ahead] layers (the other radar frames). While the
 * radar plays, [ring] is false for its frames, or every frame would download its own ring.
 */
internal fun tileWants(v: TileView, layers: List<TileLayer>, ahead: List<TileLayer>, ring: Boolean = true): List<TileWant> {
    val out = LinkedHashMap<String, TileWant>()
    /** Adds one layer's tiles at its zoom (or [up] levels rougher). */
    fun add(l: TileLayer, margin: Int, up: Int, must: Boolean) {
        val z = (v.zoomFor(l.minZ, l.maxZ) - up).coerceAtLeast(l.minZ)
        v.tiles(z, margin).forEach { t -> l.sourcesFor(t).forEach { s -> TileWant(s, t, must).let { out.putIfAbsent(it.key, it) } } }
    }
    layers.forEach { add(it, 0, 3, true) }
    layers.forEach { add(it, 0, 0, true) }
    (if (ring) layers else layers.take(1)).forEach { add(it, 1, 0, true) }
    ahead.forEach { add(it, 0, 0, false) }
    ahead.forEach { add(it, 0, 3, false) }
    return out.values.toList()
}

/** Thrown when the server asks us to slow down. */
internal class ServerBusy(val waitMs: Long) : IOException("Server busy")

/** Downloads one tile. Connections are left open for reuse, which matters with many small files. */
internal fun downloadTile(url: String): ByteArray {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 15_000
    conn.setRequestProperty("User-Agent", Http.USER_AGENT)
    val code = conn.responseCode
    if (code == 200) return conn.inputStream.use { it.readBytes() }
    conn.errorStream?.use { it.readBytes() }
    if (code == 429 || code == 503) throw ServerBusy((conn.getHeaderField("Retry-After")?.toLongOrNull() ?: 5L).coerceIn(1, 60) * 1000)
    throw IOException("HTTP $code")
}

/**
 * Downloads and keeps map tiles. Give it the wanted tiles with [want] whenever the view changes: a
 * few workers take them in order, so anything no longer wanted is simply never started. A failed
 * tile is tried again after a growing pause. [onTile] is called (from any thread) when one arrives.
 */
internal class TileStore(
    private val dir: File,
    memoryBytes: Int,
    private val fetch: (String) -> ByteArray = ::downloadTile,
    private val onTile: () -> Unit,
) {
    /** A downloaded tile. [bitmap] is null when it's completely transparent (no rain there). */
    class Tile(val bitmap: Bitmap?, val at: Long)
    /** How often a tile has failed and when to try it again. */
    private class Failure(val count: Int, val retryAt: Long)

    private val memory = object : LruCache<String, Tile>(memoryBytes) {
        override fun sizeOf(key: String, value: Tile) = value.bitmap?.allocationByteCount ?: 64
    }
    private val lock = Any()
    private val busy = HashSet<String>()
    private val failures = HashMap<String, Failure>()
    private var pausedUntil = 0L
    private var wanted: List<TileWant> = emptyList()
    private val changed = MutableStateFlow(0)
    private var scope: CoroutineScope? = null

    /** Starts the workers. */
    fun start() {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = s
        s.launch { runCatching { trimDisk() } }
        repeat(WORKERS) { s.launch { work() } }
    }

    /** Stops the workers. Tiles already loaded stay in memory. */
    fun stop() { scope?.cancel(); scope = null }

    /** Replaces the list of wanted tiles, most important first. */
    fun want(list: List<TileWant>) {
        synchronized(lock) { wanted = list }
        changed.update { it + 1 }
    }

    /** A tile from memory, or null if it isn't loaded. */
    fun peek(key: String): Tile? = memory.get(key)

    /** True once a tile has arrived, or has failed often enough that waiting longer is pointless. */
    fun settled(key: String): Boolean = memory.get(key) != null || synchronized(lock) { (failures[key]?.count ?: 0) >= 3 }

    /** One worker: takes the most important tile that isn't loaded, or waits for a change. */
    private suspend fun work() {
        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
            val seen = changed.value
            val next = next()
            // Also wakes up now and then, since a failed tile's pause may be over.
            if (next == null) { withTimeoutOrNull(500) { changed.first { it != seen } }; continue }
            try { load(next) } finally { synchronized(lock) { busy -= next.key } }
        }
    }

    /** Picks the next tile to load and marks it as being worked on. */
    private fun next(): TileWant? = synchronized(lock) {
        val now = System.currentTimeMillis()
        if (now < pausedUntil) return null
        // Fetching ahead must never push out tiles that are on screen.
        val room = memory.size() < memory.maxSize() * 0.9
        wanted.firstOrNull { w ->
            w.key !in busy && (w.must || room) && (failures[w.key]?.retryAt ?: 0) <= now &&
                memory.get(w.key).let { it == null || now - it.at > w.source.ttlMs }
        }?.also { busy += it.key }
    }

    /** Loads a tile from disk or the network. */
    private fun load(w: TileWant) {
        val file = File(dir, w.key.replace(Regex("[^A-Za-z0-9_-]"), "_"))
        try {
            val now = System.currentTimeMillis()
            var at = file.lastModified()
            val saved = if (at > 0 && now - at <= w.source.ttlMs) runCatching { decode(file.readBytes(), at) }.getOrNull() else null
            val tile = saved ?: run {
                val bytes = fetch(w.source.url(w.pos.z, w.pos.wrappedX, w.pos.y))
                at = now
                decode(bytes, at).also { runCatching { dir.mkdirs(); val part = File(dir, file.name + ".part"); part.writeBytes(bytes); part.renameTo(file) } }
            }
            memory.put(w.key, tile)
            synchronized(lock) { failures -= w.key }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val now = System.currentTimeMillis()
            synchronized(lock) {
                if (e is ServerBusy) pausedUntil = maxOf(pausedUntil, now + e.waitMs)
                val count = (failures[w.key]?.count ?: 0) + 1
                failures[w.key] = Failure(count, now + minOf(30_000L, 700L shl minOf(count, 6)))
            }
        }
        onTile()
    }

    /** Decodes a tile, dropping the pixels of one that's fully transparent. */
    private fun decode(bytes: ByteArray, at: Long): Tile {
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("Not an image")
        if (!b.hasAlpha()) return Tile(b, at)
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        return if (px.all { it ushr 24 == 0 }) { b.recycle(); Tile(null, at) } else Tile(b, at)
    }

    /** Deletes radar frames that have expired, then the oldest files while the cache is too big. */
    private fun trimDisk() {
        val now = System.currentTimeMillis()
        val files = dir.listFiles().orEmpty().filter { f ->
            if (f.name.startsWith("rv") && now - f.lastModified() > 3 * 3_600_000L) { f.delete(); false } else true
        }.sortedBy { it.lastModified() }
        var total = files.sumOf { it.length() }
        for (f in files) { if (total <= DISK_BYTES) break; total -= f.length(); f.delete() }
    }

    private companion object {
        /** Downloads at the same time, across all layers. */
        const val WORKERS = 6
        /** Most space map tiles may use on disk. */
        const val DISK_BYTES = 60L * 1024 * 1024
    }
}

/**
 * Draws [layers] (bottom first) from [store]. A tile that isn't loaded yet is filled in with a
 * sharper or rougher one that is, so panning and zooming don't leave holes. [onView] is told when
 * the visible area changes.
 */
internal class TileOverlay(private val store: TileStore, private val tileSize: Int, private val onView: (TileView) -> Unit) : Overlay() {
    var layers: List<TileLayer> = emptyList()
    private var last: TileView? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = Rect()
    private val src = Rect()

    override fun draw(canvas: Canvas, projection: Projection) {
        val r = projection.intrinsicScreenRect
        val c = projection.currentCenter
        val v = TileView.of(c.latitude, c.longitude, projection.worldMapSize, r.width(), r.height(), tileSize)
        if (v != last) { last = v; onView(v) }
        draw(canvas, v)
    }

    /** Draws every layer for view [v]. */
    fun draw(canvas: Canvas, v: TileView) = layers.forEach { l ->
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
