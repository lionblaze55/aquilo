/*
 * Checks the radar map: that tiles cover the screen without holes or seams, load in a sensible
 * order, recover from failures, redraw the map when they arrive, and that the whole screen works
 * against a slow and unreliable server.
 */
package io.github.lionblaze55.aquilo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.IntSize
import io.github.lionblaze55.aquilo.ui.AquiloTheme
import io.github.lionblaze55.aquilo.ui.app.Screen
import io.github.lionblaze55.aquilo.ui.app.restoreScreen
import io.github.lionblaze55.aquilo.ui.app.save
import io.github.lionblaze55.aquilo.ui.radar.MapCamera
import io.github.lionblaze55.aquilo.ui.radar.MapNet
import io.github.lionblaze55.aquilo.ui.radar.RadarScreen
import io.github.lionblaze55.aquilo.ui.radar.ServerBusy
import io.github.lionblaze55.aquilo.ui.radar.TileLayer
import io.github.lionblaze55.aquilo.ui.radar.TilePainter
import io.github.lionblaze55.aquilo.ui.radar.TilePos
import io.github.lionblaze55.aquilo.ui.radar.TileSource
import io.github.lionblaze55.aquilo.ui.radar.TileStore
import io.github.lionblaze55.aquilo.ui.radar.TileView
import io.github.lionblaze55.aquilo.ui.radar.frameIndex
import io.github.lionblaze55.aquilo.ui.radar.mapGestures
import io.github.lionblaze55.aquilo.ui.radar.parseFrames
import io.github.lionblaze55.aquilo.ui.radar.tileWants
import io.github.lionblaze55.aquilo.ui.radar.webX
import io.github.lionblaze55.aquilo.ui.radar.webY
import io.github.lionblaze55.aquilo.ui.tiles.TileKind
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The radar and satellite map. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w400dp-h860dp-xhdpi")
class RadarTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** A PNG tile filled with [color], with an optional rain-like blob. */
    private fun png(color: Int, blob: Int? = null, shift: Float = 0f): ByteArray {
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        b.eraseColor(color)
        blob?.let { Canvas(b).drawCircle(90f + shift, 128f, 60f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = it }) }
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    /** An empty cache folder. */
    private fun dir() = File.createTempFile("tiles", "").let { it.delete(); it.mkdirs(); it }

    /** Waits up to 15 seconds for [ok]. */
    private fun waitFor(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!ok()) { assertTrue("Timed out: $what", System.currentTimeMillis() < end); Thread.sleep(20) }
    }

    /** Tiles cover every pixel exactly once at many zooms and places, including the date line. */
    @Test fun tilesCoverTheScreen() {
        val r = Rect()
        for (zoom in listOf(3.0, 4.37, 5.99, 6.0, 6.6, 7.0, 7.99)) for ((lat, lon) in listOf(43.45 to -76.5, 0.0 to 179.9, -36.8 to -179.5,
            69.6 to 19.0)) {
            if (zoom < 4 && lat != 0.0) continue // past the pole there's no map to draw
            val v = TileView(webX(lon), webY(lat), 384 * Math.pow(2.0, zoom), 1080, 2340, 384)
            val z = v.zoomFor(0, 7)
            assertEquals(zoom.toInt(), z)
            var area = 0L
            v.tiles(z).forEach { t ->
                v.rect(t, r)
                assertTrue(t.wrappedX in 0 until (1 shl z))
                if (r.intersect(0, 0, 1080, 2340)) area += r.width().toLong() * r.height()
            }
            assertEquals("zoom $zoom at $lat,$lon", 1080L * 2340, area)
        }
    }

    /** What's on screen comes before frames fetched ahead, and nothing is asked for twice. */
    @Test fun loadsWhatYouSeeFirst() {
        val v = TileView(webX(-76.5), webY(43.45), 384 * Math.pow(2.0, 6.6), 1080, 2340, 384)
        val now = TileLayer(TileSource("now", 0, 7) { _, _, _ -> "" }); val other = TileLayer(TileSource("other", 0, 7) { _, _, _ -> "" })
        val w = tileWants(v, listOf(now), listOf(other))
        assertEquals(w.size, w.map { it.key }.toSet().size)
        assertTrue(w.takeWhile { it.source.id == "now" }.map { it.pos }.containsAll(v.tiles(6)))
        assertTrue(w.filter { it.source.id == "other" }.none { it.must })
    }

    /** Each place uses the satellite that sees it best, and Europe has none. */
    @Test fun nearestSatellite() {
        val l = TileLayer(listOf("east" to -75.2, "west" to -137.0).map { (n, lon) -> TileSource(n, 0, 7, satelliteLon = lon) { _, _, _ -> "" } })
        /** The satellites used at a longitude. */
        fun at(lon: Double, z: Int) = l.sourcesFor(TilePos(z, ((lon + 180) / 360 * (1 shl z)).toInt(), 0)).map { it.id }
        assertEquals(listOf("east"), at(-83.0, 6))
        assertEquals(listOf("west"), at(-122.0, 6))
        assertEquals(emptyList<String>(), at(25.0, 6))
        assertEquals("closest on top", "east", at(-83.0, 2).last())
    }

    /** A failed or refused tile is tried again, every arrival redraws, and a restart uses the disk. */
    @Test fun failuresRecover() {
        val calls = ConcurrentHashMap<String, AtomicInteger>(); val redraws = AtomicInteger()
        val folder = dir()
        val src = TileSource("t", 0, 7) { z, x, y -> "$z/$x/$y" }
        val v = TileView(webX(-76.5), webY(43.45), 384 * Math.pow(2.0, 6.6), 800, 1700, 384)
        val list = tileWants(v, listOf(TileLayer(src)), emptyList())
        val store = TileStore(folder, 64 shl 20, { url ->
            val n = calls.getOrPut(url) { AtomicInteger() }.incrementAndGet()
            if (n == 1 && url.hashCode() % 3 == 0) throw IOException("dropped")
            if (n == 1 && url.hashCode() % 7 == 0) throw ServerBusy(300)
            png(Color.RED)
        }) { redraws.incrementAndGet() }
        store.start(); store.want(list)
        waitFor("all tiles") { list.all { store.peek(it.key) != null } }
        waitFor("a redraw for each") { redraws.get() >= list.size }
        store.stop()
        assertTrue("some were retried", calls.values.any { it.get() > 1 })
        val offline = TileStore(folder, 64 shl 20, { throw IOException("offline") }) {}
        offline.start(); offline.want(list)
        waitFor("tiles from disk") { list.all { offline.peek(it.key) != null } }
        offline.stop()
    }

    /** With only rough tiles loaded there are still no holes, and rainless tiles take no memory. */
    @Test fun roughTilesFillIn() {
        val v = TileView(webX(-76.5), webY(43.45), 384 * Math.pow(2.0, 7.5), 800, 1700, 384)
        val src = TileSource("t", 0, 7) { z, _, _ -> "$z" }
        val store = TileStore(dir(), 64 shl 20, { png(if (it == "7") Color.TRANSPARENT else Color.RED) }) {}
        store.start()
        val layer = TileLayer(src)
        store.want(tileWants(v, listOf(layer), emptyList()).filter { it.pos.z == 4 })
        waitFor("rough tiles") { v.tiles(4).all { store.peek(src.key(it)) != null } }
        val out = Bitmap.createBitmap(800, 1700, Bitmap.Config.ARGB_8888)
        TilePainter(store).draw(Canvas(out), v, listOf(layer))
        for (x in 0 until 800 step 7) for (y in 0 until 1700 step 7) assertEquals("$x,$y", Color.RED, out.getPixel(x, y))
        store.want(tileWants(v, listOf(layer), emptyList()))
        waitFor("sharp tiles") { v.tiles(7).all { store.peek(src.key(it)) != null } }
        assertTrue(v.tiles(7).all { store.peek(src.key(it))!!.bitmap == null })
        store.stop()
    }

    /** Fingers move the map: what's under them stays there, and the map's edges stay off the screen. */
    @Test fun moving() {
        val c = MapCamera.at(43.45, -76.5, 384); c.size = IntSize(1080, 2340)
        /** The web-map position at a spot on screen. */
        fun under(p: Offset) = c.view!!.let { v -> v.cx + (p.x - v.w / 2) / v.world to v.cy + (p.y - v.h / 2) / v.world }
        /** Checks that [a] and [b] are the same spot to within a tenth of a pixel. */
        fun same(a: Pair<Double, Double>, b: Pair<Double, Double>) {
            assertEquals(a.first, b.first, 0.1 / c.view!!.world); assertEquals(a.second, b.second, 0.1 / c.view!!.world)
        }
        val finger = Offset(200f, 1500f)
        var spot = under(finger)
        c.panBy(Offset(150f, -80f)); same(spot, under(finger + Offset(150f, -80f)))
        spot = under(finger); c.zoomBy(1.7f, finger); same(spot, under(finger))
        spot = under(finger); c.zoomBy(0.3f, finger); same(spot, under(finger))
        c.zoomBy(100f, finger); assertEquals(7.99, c.zoom, 0.0)
        repeat(30) { c.zoomBy(0.5f, finger); c.panBy(Offset(-900f, 5000f)) }
        val v = c.view!!
        assertTrue("zoomed out", c.zoom < 3.1)
        assertEquals("the top edge stays at the top", 0f, v.screenY(0.0), 0.5f)
        assertTrue("round the world is fine", v.cx in 0.0..1.0)
    }

    /** Dragging, flicking, pinching and double tapping reach the camera. */
    @Test fun gestures() {
        val c = MapCamera.at(43.45, -76.5, 384)
        rule.setContent {
            Box(Modifier.fillMaxSize().testTag("map").onSizeChanged { c.size = it }.mapGestures(c, rememberCoroutineScope()))
        }
        val map = rule.onNodeWithTag("map")
        var x = c.x; val zoom = c.zoom
        // Slow drag, held still at the end: moves exactly with the finger.
        map.performTouchInput { down(center); repeat(10) { moveBy(Offset(-40f, 0f), 30) }; repeat(10) { moveBy(Offset.Zero, 50) }; up() }
        rule.waitForIdle()
        assertEquals(400.0, (c.x - x) * c.view!!.world, 45.0)
        assertEquals("a drag doesn't zoom", zoom, c.zoom, 0.0)
        x = c.x
        map.performTouchInput { swipe(center, center - Offset(400f, 0f), 80) }
        rule.waitForIdle()
        assertTrue("a flick keeps going", (c.x - x) * c.view!!.world > 600)
        map.performTouchInput { doubleClick() }
        rule.waitForIdle()
        assertEquals("double tap zooms in", minOf(zoom + 1, 7.99), c.zoom, 0.01)
        map.performTouchInput { pinch(center - Offset(300f, 0f), center - Offset(100f, 0f), center + Offset(300f, 0f), center + Offset(100f, 0f)) }
        rule.waitForIdle()
        assertTrue("pinching zooms out", c.zoom < zoom)
    }

    /** RainViewer's list is read in order, and a chosen time survives the list being refreshed. */
    @Test fun frames() {
        val f = parseFrames(list(1000, 5))
        assertEquals(5, f.size)
        assertEquals("https://host/v2/radar/1000/256/6/17/24/2/1_1.png", f[0].layer.sources[0].url(6, 17, 24))
        assertEquals("newest that isn't a forecast", 3, frameIndex(f, null, 1000 + 3 * 600 + 10))
        assertEquals(2, frameIndex(f, 1000 + 2 * 600, 0))
        assertEquals("dropped off the start", 0, frameIndex(f, 10, 0))
        assertEquals(0, frameIndex(emptyList(), null, 0))
    }

    /** Open screens survive being saved and restored. */
    @Test fun screensRestore() {
        listOf(Screen.Home, Screen.Radar("om_1"), Screen.Day("current", 3), Screen.Tile("om_2", TileKind.WIND), Screen.Moon("a|b"),
            Screen.Alerts("x"))
            .forEach { assertEquals(it, restoreScreen(it.save())) }
        assertEquals(Screen.Home, restoreScreen("something new"))
    }

    /** A RainViewer list of [n] frames, ten minutes apart. */
    private fun list(from: Long, n: Int) = """{"host":"https://host","radar":{"past":[""" +
        (0 until n).joinToString(",") { val t = from + it * 600; """{"time":$t,"path":"/v2/radar/$t"}""" } + "],\"nowcast\":[]}}"

    /** The whole screen: a list that fails at first, slow tiles, drops and refusals. */
    @Test fun wholeScreen() {
        val start = System.currentTimeMillis() / 1000 - 12 * 600
        val listCalls = AtomicInteger(); val seen = ConcurrentHashMap<String, AtomicInteger>()
        val net = MapNet(
            text = { if (listCalls.incrementAndGet() == 1) throw IOException("offline") else list(start, 13) },
            tile = { url ->
                Thread.sleep(15)
                val n = seen.getOrPut(url) { AtomicInteger() }.incrementAndGet()
                if (n == 1 && url.hashCode() % 5 == 0) throw IOException("dropped")
                if (n == 1 && url.hashCode() % 41 == 0) throw ServerBusy(200)
                when {
                    "Black_Marble" in url -> png(0xFF10182A.toInt(), 0xFF22304F.toInt())
                    "BlueMarble" in url -> png(0xFF24507A.toInt())
                    "GeoColor" in url -> png(Color.TRANSPARENT, 0xCCFFFFFF.toInt())
                    "Infrared" in url -> png(0xFF777777.toInt(), 0xFF22CC55.toInt())
                    else -> png(Color.TRANSPARENT, 0xFF0099CC.toInt(), ((url.split("/")[5].toLong() - start) / 600 * 8).toFloat())
                }
            },
        )
        rule.mainClock.autoAdvance = false
        rule.setContent { AquiloTheme { RadarScreen(Fixture.bundle(2, true).place, net) {} } }
        val screen = Bitmap.createBitmap(800, 1720, Bitmap.Config.ARGB_8888)
        /** Lets real downloads and the screen's own clock run for [ms], painting frames as a phone would. */
        fun run(ms: Long) = repeat((ms / 50).toInt()) {
            Thread.sleep(25); rule.mainClock.advanceTimeBy(50); shadowOf(android.os.Looper.getMainLooper()).idle()
            if (it % 5 == 0) rule.activity.window.decorView.draw(Canvas(screen))
        }
        /** Draws the screen as it is now, without touching the map, and saves it. */
        fun picture(name: String): Bitmap {
            val view = rule.activity.window.decorView
            val b = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(b))
            File("build/screens").mkdirs()
            File("build/screens/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return b
        }
        run(1000)
        rule.onNodeWithText("Can't reach the radar service. Trying again…").assertExists()
        run(14_000)
        assertTrue("list retried", listCalls.get() >= 2)
        val radar = picture("20_radar")
        // Every radar and base tile colour is one we drew: no untouched background shows through.
        var holes = 0
        for (x in 0 until radar.width step 5) for (y in 200 until radar.height * 2 / 3 step 5) if (radar.getPixel(x, y) == 0xFF05070D.toInt()) holes++
        assertEquals("holes in the map", 0, holes)
        assertEquals("frames loaded", 13, seen.keys.filter { "//host" in it }.map { it.split("/")[5] }.toSet().size)
        val before = seen.keys.size
        rule.onRoot().performTouchInput { swipe(center, center - Offset(500f, 0f), 200) }
        run(9000)
        assertTrue("moving the map loads more", seen.keys.size > before)
        val requests = seen.values.sumOf { it.get() }
        run(3000)
        assertTrue("stops downloading once loaded ($requests)", seen.values.sumOf { it.get() } - requests <= 2)
        rule.onNodeWithText("Satellite").performClick(); run(3000); picture("20_satellite")
        rule.onNodeWithText("Infrared").performClick(); run(3000); picture("20_infrared")
        assertFalse(seen.keys.any { "GOES-West" in it && "/6/" in it })
    }
}
