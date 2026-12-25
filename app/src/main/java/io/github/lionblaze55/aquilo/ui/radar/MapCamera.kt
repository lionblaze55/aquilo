/*
 * Where the map is looking, and the finger gestures that move it.
 */
package io.github.lionblaze55.aquilo.ui.radar

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.round
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** RainViewer's free tier serves radar up to zoom 7; zooming within 7.x just scales those tiles. */
private const val MAX_ZOOM = 7.99
/** Furthest out. */
private const val MIN_ZOOM = 3.0
/** Zoom when the map opens (about a 1000 km wide view). */
internal const val START_ZOOM = 6.6

/**
 * The map's position. [x] and [y] are the middle of the screen in web-map coordinates: 0..1 across
 * the world, with [y] pointing down. A tile is [tileSize] pixels wide on screen at whole zooms.
 */
internal class MapCamera(x: Double, y: Double, zoom: Double, val tileSize: Int) {
    var x by mutableDoubleStateOf(x); private set
    var y by mutableDoubleStateOf(y); private set
    var zoom by mutableDoubleStateOf(zoom); private set
    /** The map's size on screen, or zero before it's first laid out. */
    var size by mutableStateOf(IntSize.Zero)

    /** The whole world's width in pixels. */
    private val world get() = tileSize * 2.0.pow(zoom)

    /** What's on screen, or null before the map is laid out. */
    val view: TileView? get() = if (size.width == 0) null else TileView(x, y, world, size.width, size.height, tileSize)

    /** Moves to a position, keeping the map's top and bottom edges off the screen. */
    fun moveTo(newX: Double, newY: Double, newZoom: Double = zoom) {
        // Zoomed out further than this, the world would be shorter than the screen.
        val fits = ln(maxOf(size.height, 1).toDouble() / tileSize) / ln(2.0)
        zoom = newZoom.coerceIn(minOf(maxOf(MIN_ZOOM, fits), MAX_ZOOM), MAX_ZOOM)
        val half = (size.height / 2.0 / world).coerceAtMost(0.5)
        y = newY.coerceIn(half, 1 - half)
        x = newX.mod(1.0)
    }

    /** Moves the map along with a finger that moved by [pan] pixels. */
    fun panBy(pan: Offset) = moveTo(x - pan.x / world, y - pan.y / world)

    /** Zooms by [factor], keeping the spot under [point] (in pixels) where it is. */
    fun zoomBy(factor: Float, point: Offset) {
        val fromMiddle = point - size.toSize().center
        val before = world
        moveTo(x, y, zoom + ln(factor.toDouble()) / ln(2.0))
        val shift = 1 / before - 1 / world
        moveTo(x + fromMiddle.x * shift, y + fromMiddle.y * shift)
    }

    /** Glides to a position in degrees, the short way round the world. */
    suspend fun glideTo(lat: Double, lon: Double, toZoom: Double = START_ZOOM) {
        val fromX = x; val fromY = y; val fromZoom = zoom
        val dx = (webX(lon) - fromX).let { it - round(it) }
        val dy = webY(lat) - fromY
        animate(0f, 1f, animationSpec = tween(600)) { t, _ ->
            moveTo(fromX + dx * t, fromY + dy * t, fromZoom + (toZoom - fromZoom) * t)
        }
    }

    companion object {
        /** A camera looking at a place. */
        fun at(lat: Double, lon: Double, tileSize: Int) = MapCamera(webX(lon), webY(lat), START_ZOOM, tileSize)

        /** Keeps the position when the phone is turned. */
        fun saver(tileSize: Int) = listSaver<MapCamera, Double>(
            save = { listOf(it.x, it.y, it.zoom) },
            restore = { MapCamera(it[0], it[1], it[2], tileSize) },
        )
    }
}

/** Lets fingers move [camera]: drag, flick, pinch, and double tap to zoom in. */
internal fun Modifier.mapGestures(camera: MapCamera, scope: CoroutineScope): Modifier {
    /** The flick or zoom that's still moving the map. Touching the map stops it. */
    var moving: Job? = null
    return this
        .pointerInput(camera) {
            detectTapGestures(onDoubleTap = { point ->
                moving = scope.launch {
                    var done = 1f
                    animate(1f, 2f, animationSpec = tween(300)) { v, _ -> camera.zoomBy(v / done, point); done = v }
                }
            })
        }
        .pointerInput(camera) {
            dragAndPinch(camera, onTouch = { moving?.cancel() }) { speed ->
                moving = scope.launch {
                    var last = Offset.Zero
                    AnimationState(Offset.VectorConverter, Offset.Zero, speed).animateDecay(exponentialDecay()) {
                        camera.panBy(value - last); last = value
                    }
                }
            }
        }
}

/** Follows one or more fingers. [onFlick] gets the speed in pixels per second when the last one lifts. */
private suspend fun PointerInputScope.dragAndPinch(camera: MapCamera, onTouch: () -> Unit, onFlick: (Offset) -> Unit) = awaitEachGesture {
    val first = awaitFirstDown(requireUnconsumed = false)
    onTouch()
    val speed = VelocityTracker()
    speed.addPosition(first.uptimeMillis, first.position)
    var moved = Offset.Zero
    var dragging = false
    var pinched = false
    do {
        val event = awaitPointerEvent()
        val fingers = event.changes.count { it.pressed }
        val pan = event.calculatePan()
        moved += pan
        // A tap always wobbles a little, so small moves don't count.
        if (fingers > 1) { dragging = true; pinched = true } else if (moved.getDistance() > viewConfiguration.touchSlop) dragging = true
        if (dragging) {
            val zoom = event.calculateZoom()
            if (zoom != 1f) camera.zoomBy(zoom, event.calculateCentroid(useCurrent = false))
            if (pan != Offset.Zero) camera.panBy(pan)
            event.changes.forEach { if (it.positionChanged()) it.consume() }
        }
        if (!pinched) event.changes.forEach { speed.addPosition(it.uptimeMillis, it.position) }
    } while (fingers > 0)
    if (dragging && !pinched) speed.calculateVelocity().let { onFlick(Offset(it.x, it.y)) }
}
