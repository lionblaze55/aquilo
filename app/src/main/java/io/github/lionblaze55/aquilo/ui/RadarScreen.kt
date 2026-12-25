/*
 * Radar and satellite map. Base map: NASA Black Marble. Radar: RainViewer (free tier stops at zoom
 * 7, hence MAX_ZOOM). Satellite and infrared: NASA GIBS, no keys anywhere. osmdroid handles the
 * gestures; the tiles are loaded and drawn by MapTiles.kt.
 */
package io.github.lionblaze55.aquilo.ui

import io.github.lionblaze55.aquilo.data.Clock
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.lionblaze55.aquilo.data.services.Http
import io.github.lionblaze55.aquilo.data.Place
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderArray
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** A NASA GIBS layer's ready-made tiles. Time "default" is the latest image that's available. */
private fun gibs(layer: String, time: String, level: Int, ext: String = "png"): (Int, Int, Int) -> String = { z, x, y ->
    "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/$layer/default/$time/GoogleMapsCompatible_Level$level/$z/$y/$x.$ext"
}

/** How long a live satellite tile stays current. New scans arrive every 10 minutes. */
private const val LIVE_TTL_MS = 10 * 60_000L

/** The dark base map: land, water and city lights. */
private val BaseMap = TileLayer(TileSource("black-marble", 1, 8, url = gibs("VIIRS_Black_Marble", "2016-01-01", 8)))

/** Gap-free ground under the live colour imagery, which only covers the Americas. */
private val BlueMarble = TileLayer(TileSource("blue-marble", 1, 8, url = gibs("BlueMarble_NextGeneration", "default", 8, "jpeg")))

/** Live colour by day and infrared at night, over the Americas. */
private val LiveColour = TileLayer(listOf("GOES-East" to -75.2, "GOES-West" to -137.0).map { (sat, lon) ->
    TileSource("$sat-colour", 0, 7, LIVE_TTL_MS, lon, gibs("${sat}_ABI_GeoColor", "default", 7))
})

/** Live infrared over the Americas, the Pacific, Asia and Australia. */
private val LiveInfrared = TileLayer(
    listOf(Triple("GOES-East", "ABI", -75.2), Triple("GOES-West", "ABI", -137.0), Triple("Himawari", "AHI", 140.7)).map { (sat, camera, lon) ->
        TileSource("$sat-infrared", 0, 6, LIVE_TTL_MS, lon, gibs("${sat}_${camera}_Band13_Clean_Infrared", "default", 6))
    }, alpha = 0.85f)

// =============================================================================================
// HAND-TUNING: radar map settings.
// =============================================================================================
/** RainViewer's free tier serves radar up to zoom 7; zooming within 7.x just scales those tiles. */
private const val MAX_ZOOM = 7.99
/** Furthest out. Lower than this the world is shorter than a tall phone's screen. */
private const val MIN_ZOOM = 3.0
/** Starting zoom when the map opens (about a 1000 km wide view). */
private const val START_ZOOM = 6.6
/** Smallest tile size multiplier. Dense screens use more, so every phone needs about as many tiles. */
private const val TILE_SCALE = 1.5f
/** Radar opacity over the map (0..1). */
private const val RADAR_ALPHA = 0.78f
/** Memory for tiles. Enough for every radar frame on screen; low-memory phones get less. */
private const val TILE_MEMORY = 128 * 1024 * 1024
/** Time each frame shows while playing, and the longer pause on the newest one. */
private const val FRAME_MS = 550L
private const val LAST_FRAME_MS = 1_400L
/** Start playing after this long even if a few frames are still missing. */
private const val AUTOPLAY_WAIT_MS = 12_000L
/** How often to look for a new radar frame while the map is open. */
private const val FRAMES_REFRESH_MS = 3 * 60_000L

/** One radar frame from RainViewer: when it's for and its tiles. */
internal class Frame(val time: Long, val layer: TileLayer)

/** Reads RainViewer's list of frames, oldest first. */
internal fun parseFrames(json: String): List<Frame> {
    val o = JSONObject(json)
    val host = o.getString("host")
    val radar = o.getJSONObject("radar")
    return listOf("past", "nowcast").flatMap { key ->
        val a = radar.optJSONArray(key) ?: return@flatMap emptyList()
        (0 until a.length()).map { i ->
            val f = a.getJSONObject(i); val path = f.getString("path")
            Frame(f.getLong("time"), TileLayer(TileSource("rv${path.replace('/', '-')}", 0, 7) { z, x, y -> "$host$path/256/$z/$x/$y/2/1_1.png" }, RADAR_ALPHA))
        }
    }.sortedBy { it.time }
}

/**
 * Which frame to show for a chosen [time], or the newest one that isn't a forecast when [time] is
 * null. A time that has dropped off the start of a refreshed list gives the oldest frame.
 */
internal fun frameIndex(frames: List<Frame>, time: Long?, nowSec: Long): Int =
    if (time == null) frames.indexOfLast { it.time <= nowSec }.coerceAtLeast(0)
    else frames.indexOfLast { it.time <= time }.coerceAtLeast(0)

/** Where the map gets its data. Tests swap in their own. */
internal class MapNet(
    val text: suspend (String) -> String = { Http.get(it) },
    val tile: (String) -> ByteArray = ::downloadTile,
)

/** What the map shows over the base map. */
private enum class Layer(val label: String) { RADAR("Radar"), SATELLITE("Satellite"), INFRARED("Infrared") }

/**
 * The radar and satellite map: animated rain radar from RainViewer, or live satellite and
 * infrared from NASA GIBS, over a dark base map, with play controls and a time slider.
 */
@Composable
fun RadarScreen(place: Place, onBack: () -> Unit) = RadarScreen(place, MapNet(), onBack)

/** [RadarScreen] with its data coming from [net]. */
@Composable
internal fun RadarScreen(place: Place, net: MapNet, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var frames by remember { mutableStateOf(emptyList<Frame>()) }
    var failed by remember { mutableStateOf(false) }
    var layer by rememberSaveable { mutableStateOf(Layer.RADAR) }
    /** The chosen frame's time, or null to stay on the newest. */
    var time by remember { mutableStateOf<Long?>(null) }
    // Starts paused on the newest frame; plays by itself once the frames have loaded.
    var playing by remember { mutableStateOf(false) }
    /** Set once the user plays, pauses or scrubs, so we don't override their choice. */
    var userTouched by remember { mutableStateOf(false) }
    /** Frames whose on-screen tiles have arrived. Playing steps through these. */
    var ready by remember { mutableStateOf(emptySet<Int>()) }
    radar24h = android.text.format.DateFormat.is24HourFormat(ctx)
    val index = frameIndex(frames, time, Clock.nowSec())

    // Latitude, longitude and zoom, kept when the phone is turned.
    val camera = rememberSaveable { doubleArrayOf(place.lat, place.lon, START_ZOOM) }
    val views = remember { MutableStateFlow<TileView?>(null) }
    val scale = remember { maxOf(TILE_SCALE, ctx.resources.displayMetrics.density / 2f) }
    val redraw = remember { arrayOf<() -> Unit>({}) }
    val store = remember {
        val low = ctx.getSystemService(android.app.ActivityManager::class.java).isLowRamDevice
        TileStore(File(ctx.cacheDir, "maptiles"), if (low) TILE_MEMORY / 3 else TILE_MEMORY, net.tile) { redraw[0]() }
    }
    val overlay = remember { TileOverlay(store, (256 * scale).toInt()) { views.value = it } }
    val map = remember {
        Configuration.getInstance().userAgentValue = ctx.packageName
        // The overlay brings its own tiles, so osmdroid gets a provider that never loads anything.
        val none = MapTileProviderArray(XYTileSource("none", 0, 8, 256, "", arrayOf("")), null, emptyArray())
        MapView(ctx, none).apply {
            redraw[0] = { postInvalidate() }
            overlayManager.tilesOverlay.isEnabled = false
            overlayManager.tilesOverlay.setLoadingBackgroundColor(0xFF05070D.toInt())
            setBackgroundColor(0xFF05070D.toInt())
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = false
            tilesScaleFactor = scale
            minZoomLevel = MIN_ZOOM
            maxZoomLevel = MAX_ZOOM
            isHorizontalMapRepetitionEnabled = true
            isVerticalMapRepetitionEnabled = false
            setScrollableAreaLimitLatitude(85.05, -85.05, 0)
            controller.setZoom(camera[2])
            controller.setCenter(GeoPoint(camera[0], camera[1]))
            overlays.add(overlay)
            val dot = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).also { b ->
                val c = android.graphics.Canvas(b)
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.color = 0x553E91FF; c.drawCircle(24f, 24f, 24f, p)
                p.color = android.graphics.Color.WHITE; c.drawCircle(24f, 24f, 12f, p)
                p.color = 0xFF3E91FF.toInt(); c.drawCircle(24f, 24f, 9f, p)
            }
            overlays.add(Marker(this).apply {
                position = GeoPoint(place.lat, place.lon)
                icon = BitmapDrawable(ctx.resources, dot)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                title = place.name
                setInfoWindow(null)
            })
        }
    }

    // The list of frames: loaded on opening, on coming back to the app and every few minutes, since
    // RainViewer deletes old frames. Tries again by itself when it can't be reached.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var tries = 0
            while (true) {
                val list = runCatching { parseFrames(net.text("https://api.rainviewer.com/public/weather-maps.json")) }.getOrNull()
                failed = list.isNullOrEmpty()
                if (!list.isNullOrEmpty()) {
                    tries = 0
                    if (list.map { it.time } != frames.map { it.time }) { ready = emptySet(); frames = list }
                } else tries++
                delay(if (failed) minOf(30_000L, 2_000L shl minOf(tries, 4)) else FRAMES_REFRESH_MS)
            }
        }
    }

    // Draw the chosen layer, and ask for its tiles whenever the map moves.
    LaunchedEffect(layer, frames, index, playing) {
        overlay.layers = when (layer) {
            Layer.RADAR -> listOfNotNull(BaseMap, frames.getOrNull(index)?.layer)
            Layer.SATELLITE -> listOf(BlueMarble, LiveColour)
            Layer.INFRARED -> listOf(BaseMap, LiveInfrared)
        }
        map.invalidate()
        // The other frames: the next few to be shown first, so playing never waits for one.
        val ahead = if (layer == Layer.RADAR && frames.isNotEmpty()) (1 until frames.size).map { frames[(index + it) % frames.size].layer } else emptyList()
        views.filterNotNull().distinctUntilChangedBy { v -> v.tiles(v.zoomFor(0, 8)).toSet() }
            .collect { v -> store.want(tileWants(v, overlay.layers, ahead, ring = layer != Layer.RADAR || !playing)) }
    }

    // Keep track of which frames are complete for what's on screen.
    LaunchedEffect(frames, layer) {
        while (layer == Layer.RADAR && frames.isNotEmpty()) {
            views.value?.let { v ->
                val tiles = v.tiles(v.zoomFor(0, 7))
                ready = frames.indices.filter { i -> val s = frames[i].layer.sources[0]; tiles.all { store.settled(s.key(it)) } }.toSet()
            }
            delay(200)
        }
    }

    // Start playing once every frame is in, or most are and the rest are slow.
    LaunchedEffect(frames.isNotEmpty(), layer) {
        if (frames.isEmpty() || layer != Layer.RADAR) return@LaunchedEffect
        withTimeoutOrNull(AUTOPLAY_WAIT_MS) { snapshotFlow { frames.isNotEmpty() && ready.size == frames.size }.first { it } }
        snapshotFlow { ready.size * 2 >= frames.size }.first { it }
        if (!userTouched) playing = true
    }

    LaunchedEffect(playing, layer) {
        while (playing && layer == Layer.RADAR) {
            val at = frameIndex(frames, time, Clock.nowSec())
            delay(if (at == frames.lastIndex) LAST_FRAME_MS else FRAME_MS)
            // Step to the next frame that's loaded, skipping any still arriving.
            val next = (1..frames.size).map { (at + it) % frames.size }.firstOrNull { it in ready } ?: continue
            time = frames[next].time
        }
    }

    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> store.start()
                Lifecycle.Event.ON_STOP -> store.stop()
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> {}
            }
        }
        // osmdroid's old cache could grow to 600 MB and isn't used any more.
        Thread { File(ctx.cacheDir, "osmdroid").deleteRecursively() }.start()
        val moves = object : MapListener {
            /** Remembers where the map is. */
            private fun note(): Boolean {
                val c = map.mapCenter
                camera[0] = c.latitude; camera[1] = c.longitude; camera[2] = map.zoomLevelDouble
                return false
            }
            override fun onScroll(event: ScrollEvent?) = note()
            override fun onZoom(event: ZoomEvent?) = note()
        }
        map.addMapListener(moves)
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); map.removeMapListener(moves); store.stop(); map.onPause(); map.onDetach() }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0E1116))) {
        AndroidView({ map }, Modifier.fillMaxSize())

        Row(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))).statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(place.name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                Text("Radar & satellite", color = TextDim, fontSize = 13.sp)
            }
            IconButton(onClick = { map.controller.animateTo(GeoPoint(place.lat, place.lon), START_ZOOM, 600L) }) {
                Icon(Icons.Filled.LocationOn, "Center on location", tint = Color.White)
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth()
                .clip(RoundedCornerShape(26.dp)).background(Color(0xE61B1F27)).padding(16.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Layer.values().forEach { l ->
                    val on = l == layer
                    Text(l.label, color = if (on) Color(0xFF111111) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.White.copy(alpha = 0.12f))
                            .clickable { layer = l }.padding(horizontal = 16.dp, vertical = 8.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            when {
                layer == Layer.INFRARED -> Text("Live infrared clouds · updated every 10 minutes", color = TextDim, fontSize = 13.sp)
                layer == Layer.SATELLITE -> Text("Live colour over the Americas · Blue Marble elsewhere", color = TextDim, fontSize = 13.sp)
                frames.isEmpty() && failed -> Text("Can't reach the radar service. Trying again…", color = TextDim, fontSize = 14.sp)
                frames.isEmpty() -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    Text("Loading radar…", color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp))
                }
                else -> {
                    val fr = frames.getOrNull(index)
                    val now = Clock.nowSec()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(Color.White).clickable { userTouched = true; playing = !playing },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (playing) Canvas(Modifier.size(14.dp)) {
                                drawRoundRect(Color(0xFF111111), Offset(0f, 0f), Size(size.width * 0.33f, size.height), CornerRadius(2f))
                                drawRoundRect(Color(0xFF111111), Offset(size.width * 0.67f, 0f), Size(size.width * 0.33f, size.height), CornerRadius(2f))
                            } else Icon(Icons.Filled.PlayArrow, "Play", tint = Color(0xFF111111))
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    (if (fr != null && fr.time > now) "Forecast · " else "") + fmtTime(fr?.time),
                                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                )
                                if (ready.size < frames.size) Text(
                                    "  ·  Loading ${ready.size} of ${frames.size}",
                                    color = TextDim, fontSize = 12.sp,
                                )
                            }
                            Slider(
                                value = index.toFloat(),
                                onValueChange = { v -> userTouched = true; playing = false; frames.getOrNull(v.roundToInt())?.let { time = it.time } },
                                valueRange = 0f..(frames.size - 1).coerceAtLeast(1).toFloat(),
                                steps = (frames.size - 2).coerceAtLeast(0),
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = AccentBlue, inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                                    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                                modifier = Modifier.height(32.dp),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text("Light", color = TextFaint, fontSize = 11.sp)
                        Canvas(Modifier.weight(1f).height(6.dp).padding(horizontal = 8.dp)) {
                            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF88DDEE), Color(0xFF0099CC), Color(0xFF005588), Color(0xFFFFEE00), Color(0xFFFF4400), Color(0xFFC10000))), cornerRadius = CornerRadius(size.height / 2))
                        }
                        Text("Heavy", color = TextFaint, fontSize = 11.sp)
                    }
                }
            }
            Text(
                if (layer == Layer.SATELLITE) "Imagery: NASA GIBS · GOES (NOAA), Blue Marble · Map: NASA Black Marble"
                else if (layer == Layer.INFRARED) "Imagery: NASA GIBS · GOES (NOAA), Himawari-9 (JMA) · Map: NASA Black Marble"
                else "Weather data by RainViewer · Map: NASA Black Marble",
                color = TextFaint, fontSize = 10.sp,
                modifier = Modifier.padding(top = 10.dp).then(
                    if (layer == Layer.RADAR) Modifier.clickable {
                        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.rainviewer.com/"))) }
                    } else Modifier
                ),
            )
        }
        Spacer(Modifier.width(0.dp))
    }
}

private var radar24h = false

/** Day and time label for a frame ("Sun 3:40 PM"), or empty when there isn't one. */
private fun fmtTime(t: Long?): String {
    if (t == null) return ""
    return SimpleDateFormat(if (radar24h) "EEE HH:mm" else "EEE h:mm a", Locale.getDefault()).format(Date(t * 1000))
}
