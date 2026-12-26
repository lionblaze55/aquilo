/*
 * The radar and satellite map.
 *
 *   MapLayers.kt    where the pictures come from
 *   RadarFrames.kt  the radar's frames and the play button
 *   MapCamera.kt    where the map is looking, and finger gestures
 *   TileView.kt     which tiles that needs and where they go
 *   TileStore.kt    downloads and keeps tiles
 *   TilePainter.kt  draws them
 */
package io.github.lionblaze55.aquilo.ui.radar

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.attempt
import io.github.lionblaze55.aquilo.data.services.Http
import io.github.lionblaze55.aquilo.ui.AccentBlue
import io.github.lionblaze55.aquilo.ui.AppIcons
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.TextFaint
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.round
import kotlin.math.roundToInt
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Smallest tile size multiplier. Dense screens use more, so every phone needs about as many tiles. */
private const val TILE_SCALE = 1.5f
/** Memory for tiles. Enough for every radar frame on screen; low-memory phones get a third. */
private const val TILE_MEMORY = 128 * 1024 * 1024

private val MapBackground = Color(0xFF05070D)
private val PanelColour = Color(0xE61B1F27)
private val DarkOnWhite = Color(0xFF111111)
/** Light to heavy rain, matching RainViewer's tiles. */
private val RainColours = listOf(0xFF88DDEE, 0xFF0099CC, 0xFF005588, 0xFFFFEE00, 0xFFFF4400, 0xFFC10000).map { Color(it) }

/** Where the map gets its data. Tests swap in their own. */
internal class MapNet(
    val text: suspend (String) -> String = { Http.get(it) },
    val tile: (String) -> ByteArray = ::downloadTile,
)

/** The radar and satellite map, opened on [place]. */
@Composable
fun RadarScreen(place: Place, onBack: () -> Unit) = RadarScreen(place, MapNet(), onBack)

/** [RadarScreen] with its data coming from [net]. */
@Composable
internal fun RadarScreen(place: Place, net: MapNet, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val tileSize = remember { (256 * maxOf(TILE_SCALE, density / 2f)).toInt() }
    val camera = rememberSaveable(saver = MapCamera.saver(tileSize)) { MapCamera.at(place.lat, place.lon, tileSize) }
    val player = remember { RadarPlayer(net) }
    var layer by rememberSaveable { mutableStateOf(Layer.RADAR) }

    Box(Modifier.fillMaxSize().background(MapBackground)) {
        TileMap(place, camera, player, layer, net)
        TopBar(place.name, onBack) { scope.launch { camera.glideTo(place.lat, place.lon) } }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth()
                .clip(RoundedCornerShape(26.dp)).background(PanelColour).padding(16.dp)
        ) {
            LayerButtons(layer) { layer = it }
            Spacer(Modifier.height(12.dp))
            when (layer) {
                Layer.RADAR -> RadarControls(player)
                Layer.SATELLITE -> Text("Live colour over the Americas · Blue Marble elsewhere", color = TextDim, fontSize = 13.sp)
                Layer.INFRARED -> Text("Live infrared clouds · updated every 10 minutes", color = TextDim, fontSize = 13.sp)
            }
            Credits(layer)
        }
    }
}

/** The map itself, with a dot on [place]. Also runs the downloads and the radar player. */
@Composable
private fun TileMap(place: Place, camera: MapCamera, player: RadarPlayer, layer: Layer, net: MapNet) {
    val ctx = LocalContext.current
    /** Set whenever a tile arrives, from any thread. Drawing reads it, so the map is drawn again. */
    val arrived = remember { mutableStateOf(Unit, neverEqualPolicy()) }
    val store = remember { TileStore(File(ctx.cacheDir, "maptiles"), tileMemory(ctx), net.tile) { arrived.value = Unit } }
    val painter = remember { TilePainter(store) }
    val layers = when (layer) {
        Layer.RADAR -> listOfNotNull(BaseMap, player.current?.layer)
        Layer.SATELLITE -> listOf(BlueMarble, LiveColour)
        Layer.INFRARED -> listOf(BaseMap, LiveInfrared)
    }
    MapJobs(camera, player, layer, layers, store)
    Canvas(
        Modifier.fillMaxSize().clipToBounds().onSizeChanged { camera.size = it; camera.moveTo(camera.x, camera.y) }
            .mapGestures(camera, rememberCoroutineScope())
    ) {
        arrived.value
        val view = camera.view ?: return@Canvas
        drawIntoCanvas { painter.draw(it.nativeCanvas, view, layers) }
        // The world repeats sideways, so use the copy of the place nearest the middle.
        val x = webX(place.lon).let { it + round(view.cx - it) }
        val dot = Offset(view.screenX(x), view.screenY(webY(place.lat)))
        drawCircle(AccentBlue.copy(alpha = 0.33f), 8.dp.toPx(), dot)
        drawCircle(Color.White, 4.dp.toPx(), dot)
        drawCircle(AccentBlue, 3.dp.toPx(), dot)
    }
}

/** Everything that runs while the map is open. It all stops when the app leaves the screen. */
@Composable
private fun MapJobs(camera: MapCamera, player: RadarPlayer, layer: Layer, layers: List<TileLayer>, store: TileStore) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            store.start()
            try { awaitCancellation() } finally { store.stop() }
        }
    }
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { player.keepListFresh() } }

    // Ask for tiles whenever the map moves onto new ones.
    LaunchedEffect(layer, player.frames, player.index, player.playing) {
        val ahead = if (layer == Layer.RADAR) player.upcoming.map { it.layer } else emptyList()
        val ring = layer != Layer.RADAR || !player.playing
        snapshotFlow { camera.view }.filterNotNull().distinctUntilChangedBy { it.tiles(it.zoomFor(0, 8)).toSet() }
            .collect { store.want(tileWants(it, layers, ahead, ring)) }
    }
    if (layer == Layer.RADAR) {
        LaunchedEffect(player.frames) { player.watchTiles(camera, store) }
        LaunchedEffect(player.frames.isNotEmpty()) { player.startByItself() }
        LaunchedEffect(player.playing) { player.play() }
    }
}

/** Memory to use for tiles on this phone. */
private fun tileMemory(ctx: Context): Int =
    if (ctx.getSystemService(ActivityManager::class.java).isLowRamDevice) TILE_MEMORY / 3 else TILE_MEMORY

/** Back button, the place's name and a button that returns to it. */
@Composable
private fun TopBar(name: String, onBack: () -> Unit, onCenter: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))).statusBarsPadding().padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(AppIcons.Back, "Back", tint = Color.White) }
        Column(Modifier.weight(1f)) {
            Text(name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            Text("Radar & satellite", color = TextDim, fontSize = 13.sp)
        }
        IconButton(onClick = onCenter) { Icon(AppIcons.Location, "Center on location", tint = Color.White) }
    }
}

/** Radar, Satellite and Infrared buttons. */
@Composable
private fun LayerButtons(selected: Layer, onSelect: (Layer) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Layer.entries.forEach { l ->
            val on = l == selected
            Text(
                l.label, color = if (on) DarkOnWhite else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.White.copy(alpha = 0.12f))
                    .clickable { onSelect(l) }.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

/** Play button, time slider and rain colours, or a message while there are no frames. */
@Composable
private fun RadarControls(player: RadarPlayer) {
    if (player.frames.isEmpty()) {
        if (player.failed) Text("Can't reach the radar service. Trying again…", color = TextDim, fontSize = 14.sp)
        else Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            Text("Loading radar…", color = TextDim, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp))
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        PlayButton(player.playing) { player.toggle() }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(timeLabel(player.current), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (player.loaded.size < player.frames.size) {
                    Text("  ·  Loading ${player.loaded.size} of ${player.frames.size}", color = TextDim, fontSize = 12.sp)
                }
            }
            TimeSlider(player)
        }
    }
    RainLegend()
}

/** The round play and pause button. */
@Composable
private fun PlayButton(playing: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White).clickable(onClickLabel = if (playing) "Pause" else "Play",
        onClick = onClick), contentAlignment = Alignment.Center) {
        if (!playing) Icon(AppIcons.Play, "Play", tint = DarkOnWhite)
        else Canvas(Modifier.size(14.dp)) {
            val bar = Size(size.width * 0.33f, size.height)
            drawRoundRect(DarkOnWhite, Offset.Zero, bar, CornerRadius(2f))
            drawRoundRect(DarkOnWhite, Offset(size.width * 0.67f, 0f), bar, CornerRadius(2f))
        }
    }
}

/** Slides through the radar's frames. */
@Composable
private fun TimeSlider(player: RadarPlayer) {
    val count = player.frames.size
    val slider = remember(count) { SliderState(steps = (count - 2).coerceAtLeast(0), trackRange = 0f..(count - 1).coerceAtLeast(1).toFloat()) }
    // Follows along while the radar plays. A slider doesn't do that by itself.
    slider.value = player.index.toFloat()
    Slider(
        slider,
        onValueChange = { player.show(it.roundToInt()) },
        colors = SliderDefaults.colors(
            thumbColor = Color.White, activeTrackColor = AccentBlue, inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
        ),
        modifier = Modifier.height(32.dp),
    )
}

/** What the rain colours mean. */
@Composable
private fun RainLegend() {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        Text("Light", color = TextFaint, fontSize = 11.sp)
        Canvas(Modifier.weight(1f).height(6.dp).padding(horizontal = 8.dp)) {
            drawRoundRect(Brush.horizontalGradient(RainColours), cornerRadius = CornerRadius(size.height / 2))
        }
        Text("Heavy", color = TextFaint, fontSize = 11.sp)
    }
}

/** Who made the pictures. The services require this, so keep it on screen. */
@Composable
private fun Credits(layer: Layer) {
    val ctx = LocalContext.current
    val open = Modifier.clickable { attempt("open the browser") { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.rainviewer.com/"))) } }
    Text(
        layer.credits, color = TextFaint, fontSize = 10.sp,
        modifier = Modifier.padding(top = 10.dp).then(if (layer == Layer.RADAR) open else Modifier),
    )
}

/** A frame's day and time ("Sun 3:40 PM"), marked when it's a forecast. */
@Composable
private fun timeLabel(frame: Frame?): String {
    if (frame == null) return ""
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "EEE HH:mm" else "EEE h:mm a"
    val time = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(frame.time * 1000))
    return if (frame.time > Clock.nowSec()) "Forecast · $time" else time
}
