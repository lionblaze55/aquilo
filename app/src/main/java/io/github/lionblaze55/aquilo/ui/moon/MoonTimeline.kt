/*
 * The timeline under the moon: the next 30 nights and the main phases.
 */
package io.github.lionblaze55.aquilo.ui.moon

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Astronomy
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.sky.MoonRender
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Nights on the timeline. */
private const val NIGHTS = 30

/**
 * The next 30 nights: tonight on the left, a month ahead on the right. Each night's moon sits above
 * the track, and the main phases are marked below it with their dates. Drag sideways or tap to
 * pick a night. Dragging up or down still scrolls the page.
 */
@Composable
internal fun MoonTimeline(b: WeatherBundle, now: Long, offsetDays: Float, onPick: (Float) -> Unit) {
    val moons = remember(now) { List(NIGHTS) { Astronomy.moonIllumination(now + it * 86_400_000L).phase.toFloat() } }
    val marks = remember(now) { mainPhases(b, now) }
    val measurer = rememberTextMeasurer()
    val picked = offsetDays.roundToInt().coerceIn(0, NIGHTS - 1)
    /** The night under a touch at [x] on a track [width] wide. */
    fun nightAt(x: Float, width: Int) = (x / width * NIGHTS - 0.5f).roundToInt().coerceIn(0, NIGHTS - 1).toFloat()
    Spacer(
        Modifier.fillMaxWidth().height(104.dp).padding(horizontal = 18.dp)
            .pointerInput(now) { detectHorizontalDragGestures { change, _ -> change.consume(); onPick(nightAt(change.position.x, size.width)) } }
            .pointerInput(now) { detectTapGestures { onPick(nightAt(it.x, size.width)) } }
            .drawWithCache {
                val track = MoonTrack(this)
                val name = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                val date = TextStyle(color = TextDim, fontSize = 10.sp)
                val labels = marks.map { Triple(measurer.measure(it.name, name), measurer.measure(it.date, date), track.x(it.night)) }
                val tonight = measurer.measure("Tonight", date)
                onDrawBehind {
                    with(track) {
                        moons.forEachIndexed { i, phase -> if (i != picked) drawSmallMoon(phase, i) }
                        drawTicks()
                        labels.forEach { (n, d, x) -> drawMark(n, d, x) }
                        // "Tonight" goes on the left if no phase is in the way.
                        val firstLeft = labels.firstOrNull()?.let { (n, _, x) -> x - n.size.width / 2f } ?: size.width
                        if (firstLeft > tonight.size.width + 8.dp.toPx()) drawText(tonight, topLeft = Offset(0f, trackY + 10.dp.toPx()))
                        drawPicked(moons[picked], picked)
                    }
                }
            }
    )
}

/** A main phase on the timeline. [night] is how many days from now it is. */
private class PhaseMark(val name: String, val date: String, val night: Float)

/** The new, half and full moons in the next 30 nights. */
private fun mainPhases(b: WeatherBundle, now: Long): List<PhaseMark> {
    val format = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    return listOf(0.0 to "New", 0.25 to "First Q", 0.5 to "Full", 0.75 to "Last Q").flatMap { (phase, name) ->
        val first = Astronomy.nextPhase(now / 1000, phase)
        listOf(first, Astronomy.nextPhase(first + 86_400, phase)).map { time ->
            PhaseMark(name, format.format(Instant.ofEpochSecond(time).atZone(b.zone)), (time * 1000 - now) / 86_400_000f)
        }
    }.filter { it.night in 0f..(NIGHTS - 0.5f) }.sortedBy { it.night }
}

/** Draws the parts of the timeline: moons on top, the track with ticks, and labels under it. */
private class MoonTrack(scope: CacheDrawScope) {
    private val dp = scope.density
    private val width = scope.size.width
    private val cell = width / NIGHTS
    private val moonY = 22 * dp
    private val small = (cell * 0.82f).coerceAtMost(13 * dp)
    private val big = 26 * dp
    val trackY = 50 * dp

    /** The position of a night. */
    fun x(night: Float) = (night + 0.5f) * cell

    /** A night's moon. */
    fun DrawScope.drawSmallMoon(phase: Float, night: Int) {
        val at = Offset(x(night.toFloat()), moonY)
        drawCircle(MoonShadow.copy(alpha = 0.7f), small / 2f - 0.5f, at)
        drawMoon(phase, small, at)
    }

    /** A moon of [size] pixels centred on [at]. */
    private fun DrawScope.drawMoon(phase: Float, size: Float, at: Offset) {
        val moon = MoonRender.disc(phase.coerceIn(0.001f, 0.999f), size.toInt())
        drawImage(moon, topLeft = Offset(at.x - moon.width / 2f, at.y - moon.height / 2f))
    }

    /** The track, with a tick for every night and a taller one every week. */
    fun DrawScope.drawTicks() {
        drawLine(Color.White.copy(alpha = 0.22f), Offset(x(0f), trackY), Offset(x(NIGHTS - 1f), trackY), 2 * dp, StrokeCap.Round)
        for (night in 0 until NIGHTS) {
            val week = night % 7 == 0
            val x = x(night.toFloat()); val h = (if (week) 5f else 2.5f) * dp
            drawLine(Color.White.copy(alpha = if (week) 0.45f else 0.25f), Offset(x, trackY - h), Offset(x, trackY + h), 1 * dp)
        }
    }

    /** A main phase: a dot on the track with its name and date below. */
    fun DrawScope.drawMark(name: TextLayoutResult, date: TextLayoutResult, x: Float) {
        /** Centres a label under the dot without leaving the screen. */
        fun left(label: TextLayoutResult) = (x - label.size.width / 2f).coerceIn(0f, width - label.size.width)
        drawCircle(Color(0xFFFFE9B0), 3 * dp, Offset(x, trackY))
        drawText(name, topLeft = Offset(left(name), trackY + 10 * dp))
        drawText(date, topLeft = Offset(left(date), trackY + 10 * dp + name.size.height))
    }

    /** The picked night: a bigger moon and a thumb on the track. */
    fun DrawScope.drawPicked(phase: Float, night: Int) {
        val x = x(night.toFloat())
        val at = Offset(x, moonY)
        drawLine(Color.White.copy(alpha = 0.5f), Offset(x, moonY + big / 2f), Offset(x, trackY), 1 * dp)
        drawCircle(MoonShadow.copy(alpha = 0.85f), big / 2f + 1 * dp, at)
        drawCircle(Color.White.copy(alpha = 0.6f), big / 2f + 1 * dp, at, style = Stroke(1 * dp))
        drawMoon(phase, big, at)
        drawCircle(Color.Black.copy(alpha = 0.25f), 8 * dp, Offset(x, trackY + 1 * dp))
        drawCircle(Color.White, 7 * dp, Offset(x, trackY))
    }
}

/** The dark side of the small moons. */
private val MoonShadow = Color(0xFF0A0E19)
