/*
 * Radar and satellite map (osmdroid). Base map: NASA Black Marble. Radar: RainViewer (free tier
 * stops at zoom 7, hence MAX_ZOOM). Satellite and infrared: NASA GIBS, no keys anywhere.
 * Each radar frame has its own tile layer; the animation just switches which one is visible.
 */
package io.github.lionblaze55.aquilo.ui

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import io.github.lionblaze55.aquilo.data.Api
import io.github.lionblaze55.aquilo.data.Place
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale

/** An osmdroid tile source that builds each tile URL with [url]. */
private class UrlTileSource(name: String, minZ: Int, maxZ: Int, ext: String, private val url: (z: Int, x: Int, y: Int) -> String) :
    OnlineTileSourceBase(name, minZ, maxZ, 256, ext, arrayOf("https://localhost/")) {
    override fun getTileURLString(pMapTileIndex: Long): String =
        url(MapTileIndex.getZoom(pMapTileIndex), MapTileIndex.getX(pMapTileIndex), MapTileIndex.getY(pMapTileIndex))
}

/**
 * Live NASA GIBS satellite layers (no key).
 *
 * Up to the layer's own tile limit we use GIBS's ready-made tiles (WMTS) with the time "default",
 * which means "the latest image that's actually available". These are fast and cached on NASA's
 * CDN. Asking for the current clock time instead fails with 404s for 30–45 minutes after each scan
 * (GIBS lags behind), which showed up as missing chunks. Above that zoom, NASA has no ready-made
 * tiles, so we ask the WMS service to render the area (slower, but only needed when zoomed in).
 *
 * The source name changes every 10 minutes so osmdroid's disk cache doesn't serve old scans.
 */
private class GibsLiveSource(private val layer: String, private val matrixMax: Int, maxZ: Int, private val ext: String = "png") :
    OnlineTileSourceBase("gibs-$layer-${System.currentTimeMillis() / 600_000}", 0, maxZ, 256, ".$ext", arrayOf("https://gibs.earthdata.nasa.gov/")) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex); val x = MapTileIndex.getX(pMapTileIndex); val y = MapTileIndex.getY(pMapTileIndex)
        if (z <= matrixMax) {
            return "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/$layer/default/default/GoogleMapsCompatible_Level$matrixMax/$z/$y/$x.$ext"
        }
        val o = 20037508.342789244
        val size = 2 * o / (1 shl z)
        val minX = -o + x * size; val maxY = o - y * size
        /** Coordinates formatted for a WMS bounding box. */
        fun n(v: Double) = "%.3f".format(java.util.Locale.US, v)
        return "https://gibs.earthdata.nasa.gov/wms/epsg3857/best/wms.cgi?SERVICE=WMS&REQUEST=GetMap&VERSION=1.1.1" +
            "&LAYERS=$layer&STYLES=&FORMAT=image%2Fpng&TRANSPARENT=TRUE&SRS=EPSG:3857&WIDTH=256&HEIGHT=256" +
            "&BBOX=${n(minX)},${n(maxY - size)},${n(minX + size)},${n(maxY)}"
    }
}

/** Indices of the tiles currently on screen at [maxZ] or below, for preloading. */
private fun visibleTiles(map: MapView, maxZ: Int): List<Long> {
    val z = kotlin.math.floor(map.zoomLevelDouble).toInt().coerceIn(0, maxZ)
    val bb = map.boundingBox
    val ts = MapView.getTileSystem()
    val n = 1 shl z
    val x0 = ts.getTileXFromLongitude(bb.lonWest, z); val x1 = ts.getTileXFromLongitude(bb.lonEast, z)
    val y0 = ts.getTileYFromLatitude(bb.latNorth, z).coerceIn(0, n - 1); val y1 = ts.getTileYFromLatitude(bb.latSouth, z).coerceIn(0, n - 1)
    val xs = if (x1 >= x0) (x0..x1).toList() else (x0 until n).toList() + (0..x1).toList()
    return xs.flatMap { x -> (y0..y1).map { y -> MapTileIndex.getTileIndex(z, ((x % n) + n) % n, y) } }
}

// =============================================================================================
// HAND-TUNING: radar map settings.
// =============================================================================================
/** RainViewer's free tier serves radar up to zoom 7; zooming within 7.x just scales those tiles. */
private const val MAX_ZOOM = 7.99
/** Starting zoom when the map opens (about a 1000 km wide view). Below 7, a quarter as many tiles load. */
private const val START_ZOOM = 6.6
/** Radar frames loaded at the same time while preparing the animation (newest first). */
private const val FRAMES_IN_PARALLEL = 3
/** Give up waiting on a frame's missing tiles after this long and move on (it keeps retrying). */
private const val FRAME_TIMEOUT_MS = 8_000L
/** Tile size multiplier. 1.0 = sharp but small; full screen density made zoom-7 tiles blocky. */
private const val TILE_SCALE = 1.5f
/** Radar opacity over the map (0..1). */
private const val RADAR_ALPHA = 0.78f
/** Tiles kept in memory per layer: enough for a full screen, so nothing reloads while you watch. */
private const val TILES_IN_MEMORY: Short = 30

/** One radar or satellite frame from RainViewer: when it's for and its tile path. */
private data class Frame(val time: Long, val path: String)
/** The frames RainViewer currently offers. */
private data class Frames(val host: String, val radar: List<Frame>, val infrared: List<Frame>)

/** What the map shows over the base map. */
private enum class Layer(val label: String) { RADAR("Radar"), SATELLITE("Satellite"), INFRARED("Infrared") }

/** A colour filter that only changes transparency, for the radar overlay. */
private fun alphaFilter(a: Float) = ColorMatrixColorFilter(ColorMatrix().apply { setScale(1f, 1f, 1f, a) })

/**
 * The radar and satellite map: animated rain radar from RainViewer, or live satellite and
 * infrared from NASA GIBS, over a dark base map, with play controls and a time slider.
 */
@Composable
fun RadarScreen(place: Place, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var frames by remember { mutableStateOf<Frames?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var layer by remember { mutableStateOf(Layer.RADAR) }
    var index by remember { mutableIntStateOf(0) }
    // Starts paused on the newest frame; plays by itself once the frames have loaded.
    var playing by remember { mutableStateOf(false) }
    /** Set once the user plays, pauses or scrubs, so we don't override their choice. */
    var userTouched by remember { mutableStateOf(false) }
    radar24h = android.text.format.DateFormat.is24HourFormat(ctx)

    val map = remember {
        Configuration.getInstance().apply {
            userAgentValue = ctx.packageName
            osmdroidBasePath = File(ctx.cacheDir, "osmdroid")
            osmdroidTileCache = File(ctx.cacheDir, "osmdroid/tiles")
            // Each radar frame has its own tile provider; keep their thread pools small.
            tileDownloadThreads = 3
            tileFileSystemThreads = 2
            tileDownloadMaxQueueSize = 60
            tileFileSystemMaxQueueSize = 60
            // Enough tiles in memory for a full screen per layer, so tiles aren't evicted and reloaded while you look.
            cacheMapTileCount = TILES_IN_MEMORY
        }
        MapView(ctx).apply {
            // NASA Black Marble: a dark, keyless base map (land, water and city lights).
            setTileSource(
                UrlTileSource("gibs-black-marble", 1, 8, ".png") { z, x, y ->
                    "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/VIIRS_Black_Marble/default/2016-01-01/GoogleMapsCompatible_Level8/$z/$y/$x.png"
                }
            )
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 2.5
            // RainViewer's free radar stops at zoom 7; zooming within 7.x scales those tiles up smoothly.
            maxZoomLevel = MAX_ZOOM
            // Scaling tiles by full screen density stretched zoom-7 tiles about 5x and made them blocky.
            isTilesScaledToDpi = false
            tilesScaleFactor = TILE_SCALE
            // Tiles that haven't arrived yet stay dark instead of showing a grey placeholder.
            overlayManager.tilesOverlay.setLoadingBackgroundColor(0xFF05070D.toInt())
            overlayManager.tilesOverlay.setLoadingLineColor(0xFF05070D.toInt())
            isHorizontalMapRepetitionEnabled = true
            isVerticalMapRepetitionEnabled = false
            controller.setZoom(START_ZOOM)
            controller.setCenter(GeoPoint(place.lat, place.lon))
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

    // Overlays are built once per frame list and toggled on/off for animation. The providers are
    // kept too, so frames can be preloaded before they're shown.
    val radarProviders = remember(frames) {
        frames?.radar?.map { fr ->
            MapTileProviderBasic(ctx, UrlTileSource("rv-r-${fr.time}", 0, 7, ".png") { z, x, y -> "${frames!!.host}${fr.path}/256/$z/$x/$y/2/1_1.png" })
        } ?: emptyList()
    }
    val radarOverlays = remember(radarProviders) {
        radarProviders.map { p ->
            TilesOverlay(p, ctx).apply {
                setLoadingBackgroundColor(android.graphics.Color.TRANSPARENT)
                setLoadingLineColor(android.graphics.Color.TRANSPARENT)
                setColorFilter(alphaFilter(RADAR_ALPHA))
                isEnabled = false
            }
        }
    }
    /** A live NASA GIBS layer: tiled up to its own zoom limit, then single images above it. */
    fun liveOverlay(id: String, matrixMax: Int, alpha: Float = 1f) =
        TilesOverlay(MapTileProviderBasic(ctx, GibsLiveSource(id, matrixMax, 8)), ctx).apply {
            setLoadingBackgroundColor(android.graphics.Color.TRANSPARENT)
            setLoadingLineColor(android.graphics.Color.TRANSPARENT)
            if (alpha < 1f) setColorFilter(alphaFilter(alpha))
            isEnabled = false
        }
    // Live infrared (every 10 min) from GOES-East, GOES-West and Himawari-9: together they cover the Americas, Pacific, Asia and Australia.
    val irOverlays = remember {
        listOf("GOES-East_ABI_Band13_Clean_Infrared", "GOES-West_ABI_Band13_Clean_Infrared", "Himawari_AHI_Band13_Clean_Infrared")
            .map { liveOverlay(it, matrixMax = 6, alpha = 0.85f) }
    }
    // Live colour by day / infrared at night over the Americas.
    val liveSatOverlays = remember { listOf("GOES-East_ABI_GeoColor", "GOES-West_ABI_GeoColor").map { liveOverlay(it, matrixMax = 7) } }
    // Gap-free base under the live imagery: NASA Blue Marble. (The daily VIIRS image used before has
    // black wedges between satellite passes, which looked like missing data.)
    val satOverlay = remember {
        val src = UrlTileSource("gibs-bluemarble-ng", 1, 8, ".jpeg") { z, x, y ->
            "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/BlueMarble_NextGeneration/default/default/GoogleMapsCompatible_Level8/$z/$y/$x.jpeg"
        }
        TilesOverlay(MapTileProviderBasic(ctx, src), ctx).apply {
            setLoadingBackgroundColor(android.graphics.Color.TRANSPARENT)
            setLoadingLineColor(android.graphics.Color.TRANSPARENT)
            isEnabled = false
        }
    }
    /** Radar frames whose on-screen tiles have arrived. Only these are shown in the animation. */
    var readyFrames by remember(radarProviders) { mutableStateOf(emptySet<Int>()) }

    LaunchedEffect(Unit) {
        runCatching {
            val o = JSONObject(Api.get("https://api.rainviewer.com/public/weather-maps.json"))
            fun list(parent: JSONObject?, key: String) = parent?.optJSONArray(key)?.let { a ->
                (0 until a.length()).map { a.getJSONObject(it).let { f -> Frame(f.getLong("time"), f.getString("path")) } }
            } ?: emptyList()
            val radar = o.optJSONObject("radar")
            Frames(o.getString("host"), list(radar, "past") + list(radar, "nowcast"), list(o.optJSONObject("satellite"), "infrared"))
        }.onSuccess { frames = it; index = it.radar.indexOfLast { f -> f.time <= System.currentTimeMillis() / 1000 }.coerceAtLeast(0) }
            .onFailure { error = "Couldn't load radar. Check your connection." }
    }

    // Attach overlays in z-order: satellite, infrared, radar, marker on top.
    LaunchedEffect(radarOverlays, irOverlays) {
        val marker = map.overlays.filterIsInstance<Marker>()
        map.overlays.clear()
        map.overlays.add(satOverlay)
        map.overlays.addAll(liveSatOverlays)
        map.overlays.addAll(irOverlays)
        map.overlays.addAll(radarOverlays)
        map.overlays.addAll(marker)
        map.invalidate()
    }

    LaunchedEffect(layer, index, radarOverlays, irOverlays) {
        satOverlay.isEnabled = layer == Layer.SATELLITE
        liveSatOverlays.forEach { it.isEnabled = layer == Layer.SATELLITE }
        irOverlays.forEach { it.isEnabled = layer == Layer.INFRARED }
        radarOverlays.forEachIndexed { i, o -> o.isEnabled = layer == Layer.RADAR && i == index }
        map.invalidate()
    }

    // Preload radar frames newest first, a few at a time, so the animation never shows empty
    // frames and RainViewer isn't hit by every frame at once. Polling getMapTile() also re-requests
    // any tile that failed, so gaps fill in on their own.
    LaunchedEffect(radarProviders) {
        if (radarProviders.isEmpty()) return@LaunchedEffect
        delay(250) // let the map lay out so the visible area is known
        val order = radarProviders.indices.reversed().toList()
        order.chunked(FRAMES_IN_PARALLEL).forEach { batch ->
            val start = android.os.SystemClock.uptimeMillis()
            val pending = batch.toMutableSet()
            while (pending.isNotEmpty()) {
                val tiles = visibleTiles(map, 7)
                pending.removeAll { i -> tiles.all { radarProviders[i].getMapTile(it) != null }.also { done -> if (done) readyFrames = readyFrames + i } }
                if (android.os.SystemClock.uptimeMillis() - start > FRAME_TIMEOUT_MS) { readyFrames = readyFrames + pending; break }
                delay(150)
            }
        }
    }

    // Start playing once every frame is in (or has had its chance); until then show the newest.
    LaunchedEffect(readyFrames.size, radarOverlays.size) {
        if (radarOverlays.isNotEmpty() && readyFrames.size == radarOverlays.size && !userTouched) playing = true
    }

    LaunchedEffect(playing, radarOverlays.size) {
        while (playing && radarOverlays.isNotEmpty()) {
            delay(if (index == radarOverlays.lastIndex) 1400 else 550)
            // Step to the next frame that's loaded, skipping any still arriving.
            var next = index
            for (step in 1..radarOverlays.size) {
                val cand = (index + step) % radarOverlays.size
                if (cand in readyFrames) { next = cand; break }
            }
            index = next
            // Ask for the next few frames' tiles now, so panning or zooming mid-animation fills in
            // ahead of time instead of showing gaps.
            val tiles = visibleTiles(map, 7)
            for (k in 1..3) radarProviders.getOrNull((index + k) % radarProviders.size)?.let { p -> tiles.forEach { p.getMapTile(it) } }
        }
    }

    // Satellite and infrared: nudge the map every few seconds while open, so tiles that failed
    // (busy server, flaky connection) are asked for again instead of staying as holes.
    LaunchedEffect(layer) {
        if (layer == Layer.RADAR) return@LaunchedEffect
        repeat(20) { delay(3_000); map.invalidate() }
    }

    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        map.onResume()
        onDispose { lifecycle.removeObserver(obs); map.onPause(); map.onDetach() }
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
            IconButton(onClick = { map.controller.animateTo(GeoPoint(place.lat, place.lon), 7.0, 600L) }) {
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
                error != null -> Text(error!!, color = TextDim, fontSize = 14.sp)
                frames == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    Text("Loading radar…", color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp))
                }
                else -> {
                    val fr = frames!!.radar.getOrNull(index)
                    val now = System.currentTimeMillis() / 1000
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
                                if (readyFrames.size < radarOverlays.size) Text(
                                    "  ·  Loading frames ${readyFrames.size} of ${radarOverlays.size}",
                                    color = TextDim, fontSize = 12.sp,
                                )
                            }
                            Slider(
                                value = index.toFloat(),
                                onValueChange = { userTouched = true; playing = false; index = it.toInt() },
                                valueRange = 0f..(radarOverlays.size - 1).coerceAtLeast(1).toFloat(),
                                steps = (radarOverlays.size - 2).coerceAtLeast(0),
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
