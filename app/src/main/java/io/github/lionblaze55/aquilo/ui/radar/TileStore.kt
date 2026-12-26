/*
 * Downloads map tiles in order of importance and keeps them in memory and on disk.
 */
package io.github.lionblaze55.aquilo.ui.radar

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import io.github.lionblaze55.aquilo.data.attempt
import io.github.lionblaze55.aquilo.data.services.Http
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
    if (Http.fakeNet != null) throw IOException("No internet in tests")
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 15_000
    conn.setRequestProperty("User-Agent", Http.USER_AGENT)
    val code = conn.responseCode
    if (code == 200) return conn.inputStream.use { it.readBytes() }
    // Reading the error to its end is what lets the connection be used again.
    val _ = conn.errorStream?.use { it.readBytes() }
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
        s.launch { attempt("clean up old map tiles") { trimDisk() } }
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
        while (currentCoroutineContext().isActive) {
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
                decode(bytes, at).also { attempt("save a map tile") { dir.mkdirs(); val part = File(dir,
                    file.name + ".part"); part.writeBytes(bytes); part.renameTo(file) } }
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
        // Versions before 1.5 used a map library whose cache could grow to 600 MB.
        File(dir.parentFile, "osmdroid").deleteRecursively()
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
