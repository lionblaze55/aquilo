/*
 * The radar's frames and what the play button and slider do with them.
 */
package io.github.lionblaze55.aquilo.ui.radar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.services.text
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** RainViewer's list of the frames it has. */
private const val FRAMES_URL = "https://api.rainviewer.com/public/weather-maps.json"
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
    val answer = JSONObject(json)
    val host = answer.getString("host")
    val radar = answer.getJSONObject("radar")
    return listOf("past", "nowcast").flatMap { key ->
        val list = radar.optJSONArray(key) ?: return@flatMap emptyList()
        (0 until list.length()).map { list.getJSONObject(it) }.map { Frame(it.getLong("time"), radarLayer(host, it.getString("path"))) }
    }.sortedBy { it.time }
}

/**
 * Which frame to show for a chosen [time], or the newest one that isn't a forecast when [time] is
 * null. A time that has dropped off the start of a refreshed list gives the oldest frame.
 */
internal fun frameIndex(frames: List<Frame>, time: Long?, nowSec: Long): Int =
    frames.indexOfLast { it.time <= (time ?: nowSec) }.coerceAtLeast(0)

/**
 * The radar player. It starts paused on the newest frame and plays by itself once the frames have
 * loaded. The suspend functions are jobs that [RadarScreen] runs while the map is open.
 */
internal class RadarPlayer(private val net: MapNet) {
    var frames by mutableStateOf(emptyList<Frame>()); private set
    /** True when the list of frames couldn't be loaded. */
    var failed by mutableStateOf(false); private set
    var playing by mutableStateOf(false); private set
    /** Frames whose on-screen tiles have arrived. Playing steps through these. */
    var loaded by mutableStateOf(emptySet<Int>()); private set

    /** The chosen frame's time, or null to stay on the newest. */
    private var time by mutableStateOf<Long?>(null)
    /** Set once the user plays, pauses or scrubs, so we don't override their choice. */
    private var userTouched = false

    /** The frame that's showing. */
    val index get() = frameIndex(frames, time, Clock.nowSec())
    val current: Frame? get() = frames.getOrNull(index)
    /** The other frames, the next one to be shown first. */
    val upcoming: List<Frame> get() = index.let { at -> (1 until frames.size).map { frames[(at + it) % frames.size] } }

    /** The play button. */
    fun toggle() { userTouched = true; playing = !playing }

    /** The slider. */
    fun show(i: Int) { userTouched = true; playing = false; frames.getOrNull(i)?.let { time = it.time } }

    /** Loads the list of frames now and every few minutes, since RainViewer deletes old ones. */
    suspend fun keepListFresh() {
        var tries = 0
        while (true) {
            val list = runCatching { parseFrames(net.text(FRAMES_URL)) }.getOrDefault(emptyList())
            failed = list.isEmpty()
            if (failed) tries++ else tries = 0
            if (!failed && list.map { it.time } != frames.map { it.time }) { loaded = emptySet(); frames = list }
            delay(if (failed) minOf(30_000L, 2_000L shl minOf(tries, 4)) else FRAMES_REFRESH_MS)
        }
    }

    /** Keeps [loaded] up to date for what's on screen. */
    suspend fun watchTiles(camera: MapCamera, store: TileStore) {
        while (frames.isNotEmpty()) {
            camera.view?.let { view ->
                val tiles = view.tiles(view.zoomFor(0, 7))
                loaded = frames.indices.filter { i -> val radar = frames[i].layer.sources[0]; tiles.all { store.settled(radar.key(it)) } }.toSet()
            }
            delay(200)
        }
    }

    /** Starts playing once every frame is in, or most are and the rest are slow. */
    suspend fun startByItself() {
        if (frames.isEmpty()) return
        withTimeoutOrNull(AUTOPLAY_WAIT_MS) { snapshotFlow { loaded.size == frames.size }.first { it } }
        snapshotFlow { loaded.size * 2 >= frames.size }.first { it }
        if (!userTouched) playing = true
    }

    /** Steps through the frames while playing, skipping any that are still arriving. */
    suspend fun play() {
        while (playing) {
            val at = index
            delay(if (at == frames.lastIndex) LAST_FRAME_MS else FRAME_MS)
            val next = (1..frames.size).map { (at + it) % frames.size }.firstOrNull { it in loaded } ?: continue
            time = frames[next].time
        }
    }
}
