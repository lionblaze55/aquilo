/*
 * Moon mode's first screen and the moon view: the big moon (sweeps to tonight's phase on open,
 * pale and blended into the sky by day), phase name, rise, set and distance, the 30-night timeline
 * slider (drag sideways or tap to preview a night) and, with Moon lover, a bar of four lore
 * sections whose details slide up over the moon. Also the moon view screen (MoonScreen).
 */
package io.github.lionblaze55.aquilo.ui

import io.github.lionblaze55.aquilo.data.Clock
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.border
import android.graphics.Bitmap
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.verticalScroll
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Astronomy
import io.github.lionblaze55.aquilo.data.MoonLore
import io.github.lionblaze55.aquilo.data.DistUnit
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.random.Random

private const val SYNODIC_DAYS = 29.530588

/** How much it's daytime at a place (0 = night, 1 = day), from the sun's altitude; blends through twilight. */
fun moonDaylight(ms: Long, lat: Double, lon: Double): Float {
    val alt = Astronomy.sunAltitude(ms, lat, lon).toFloat()
    val t = ((alt + 6f) / 9f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * The moon, lit for the phase, with a soft halo. [daylight] (0..1) blends from the night look
 * (dark backing, earthshine, warm halo) to the daytime look, where the unlit part disappears into
 * the blue and the lit part is pale and slightly see-through, as it is outside.
 */
fun DrawScope.drawRealMoon(phase: Float, c: Offset, r: Float, glow: Float = 1f, tilt: Float = 0f, quick: Boolean = false, daylight: Float = 0f) {
    val night = 1f - daylight
    val illum = (1 - cos(2 * Math.PI * phase).toFloat()) / 2f
    if (night > 0.01f) {
        val haloR = r * 2.6f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6DC).copy(alpha = 0.22f * glow * (0.3f + 0.7f * illum) * night), Color(0x14FFF6DC).copy(alpha = 0.08f * night), Color.Transparent), c, haloR), haloR, c)
        // At night the Moon blocks the stars behind it; earthshine keeps the dark side faintly visible.
        drawCircle(Color(0xFF0A0E19).copy(alpha = 0.92f * night), r - 1f, c)
    }
    if (daylight > 0.01f) {
        // By day only a faint brightening around the lit part.
        val haloR = r * 1.5f
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f * daylight * illum), Color.Transparent), c, haloR), haloR, c)
    }
    // The moon is rendered at one of three fixed sizes and scaled to fit. Any size in between
    // would mean a new render (and a new sphere) for every pixel the moon grows or shrinks, which
    // stutters when the layout animates. While it sweeps through the phases it's relit every
    // frame, so it uses the small copy then and full detail once it settles.
    val need = (r * 2).toInt()
    val px = when {
        quick || need <= 160 -> if (need <= 128) 128 else 256
        need <= 300 -> 256
        else -> 512
    }
    rotate(tilt, c) {
        val dst = IntSize((r * 2).toInt(), (r * 2).toInt())
        val at = IntOffset((c.x - r).toInt(), (c.y - r).toInt())
        if (night > 0.01f) {
            val tex = MoonRender.disc(phase, px)
            drawImage(tex, IntOffset.Zero, IntSize(tex.width, tex.height), at, dst, alpha = night, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
        }
        if (daylight > 0.01f) {
            val tex = MoonRender.disc(phase, px, day = true)
            drawImage(tex, IntOffset.Zero, IntSize(tex.width, tex.height), at, dst, alpha = 0.88f * daylight, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
        }
    }
}

/**
 * The big moon at the top of Moon mode and in the moon view: the moon lit for the night picked
 * on the timeline, its phase name and stats, the timeline itself, and (with Moon lover) the row of
 * lore sections. [offsetDays] is the night being previewed (0 = tonight).
 */
@Composable
fun MoonHero(
    b: WeatherBundle,
    distUnit: DistUnit,
    height: Dp,
    offsetDays: Float,
    onOffset: (Float) -> Unit,
    modifier: Modifier = Modifier,
    insetTop: Boolean = true,
    /** Force night or day (0..1); null works it out from the sun where the place is. */
    daylight: Float? = null,
    /** Moon lover: show the row of lore sections under the timeline. */
    lore: Boolean = false,
    /** Which lore section starts open (-1 = none). For screenshots. */
    loreOpen: Int = -1,
) {
    val motion = LocalMotion.current
    val is24h = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val now = remember { Clock.nowMs() }
    val todayPhase = remember(now) { Astronomy.moonIllumination(now).phase.toFloat() }

    // offsetDays: days ahead being previewed on the timeline (0 = tonight). Held by the page so the
    // moon lore section below can follow the same night.
    val targetPhase = ((todayPhase + offsetDays / SYNODIC_DAYS.toFloat()) % 1f)

    // On first show the moon sweeps through the cycle from new into tonight's phase.
    val anim = remember { Animatable(if (motion == Motion.OFF) todayPhase else 0.001f) }
    var intro by remember { mutableStateOf(motion != Motion.OFF) }
    LaunchedEffect(targetPhase) {
        if (intro && offsetDays == 0f) {
            anim.animateTo(todayPhase, tween(if (motion == Motion.FULL) 1900 else 700, easing = EaseOutSmooth))
            intro = false
        } else if (motion == Motion.OFF) { intro = false; anim.snapTo(targetPhase) }
        else { intro = false; anim.animateTo(targetPhase, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) }
    }
    val inf = rememberInfiniteTransition(label = "moon")
    val pulse by if (motion == Motion.FULL) inf.animateFloat(0.85f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Reverse), label = "glow")
    else remember { mutableStateOf(1f) }
    val tilt by if (motion == Motion.FULL) inf.animateFloat(-3f, 3f, infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse), label = "libration")
    else remember { mutableStateOf(0f) }

    val selMs = now + (offsetDays * 86_400_000L).toLong()
    val day = daylight ?: remember(offsetDays.roundToInt(), now / 60_000) { moonDaylight(selMs, b.place.lat, b.place.lon) }
    val ill = remember(offsetDays.roundToInt(), now) { Astronomy.moonIllumination(selMs) }
    val details = remember(offsetDays.roundToInt(), now) {
        val date = Instant.ofEpochMilli(selMs).atZone(b.zone).toLocalDate()
        val start = date.atStartOfDay(b.zone).toEpochSecond()
        Triple(Astronomy.moonTimes(start, b.place.lat, b.place.lon), Astronomy.moonDistanceKm(selMs), date)
    }
    val df = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
    val age = ill.phase * SYNODIC_DAYS
    val dist = if (distUnit == DistUnit.MI) "${"%,d".format((details.second / 1.609344).roundToInt())} mi" else "${"%,d".format(details.second.roundToInt())} km"

    Column(
        // A fixed height in Moon mode; Dp.Unspecified fills whatever the caller gives it (the moon view).
        modifier.fillMaxWidth().then(if (height != Dp.Unspecified) Modifier.height(height) else Modifier.fillMaxHeight())
            .then(if (insetTop) Modifier.statusBarsPadding().padding(top = 44.dp) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Moon lover: which section is open (-1 = none). Its card slides up over the moon from the
      // row of buttons, so the hero never changes height and the page scrolls the same either way.
      var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(if (lore) loreOpen else -1) }
      val loreNight = if (lore) rememberLore(b, offsetDays) else null
      Box(Modifier.weight(1f).fillMaxWidth()) {
       Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (offsetDays < 0.5f) "Tonight's moon · ${b.place.name}" else df.format(details.third) + " · " + (offsetDays.roundToInt().let { if (it == 1) "tomorrow" else "in $it days" }),
            color = TextDim, fontSize = 14.sp, maxLines = 1)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // Takes whatever height is left, up to 360 dp, so everything fits without scrolling.
            Canvas(Modifier.sizeIn(maxWidth = 360.dp, maxHeight = 360.dp).fillMaxHeight().aspectRatio(1f)) {
                val r = size.minDimension * 0.42f
                // A soft dark pool behind the moon at night; by day the moon sits straight on the blue.
                val pool = (r * 1.9f).coerceAtMost(size.width / 2f)
                if (day < 0.99f) drawCircle(Brush.radialGradient(listOf(Color(0x66000814).copy(alpha = 0.4f * (1f - day)), Color.Transparent), center, pool), pool, center)
                drawRealMoon(anim.value, center, r, pulse, tilt, quick = anim.isRunning, daylight = day)
            }
        }
        Text(Astronomy.phaseName(ill.phase), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Light,
            style = androidx.compose.ui.text.TextStyle(shadow = HeaderShadow))
        Text("${(ill.fraction * 100).roundToInt()}% illuminated · ${"%.1f".format(age)} days old", color = TextDim, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("Moonrise", details.first.first?.let { Summary.timeLabel(b, it, is24h) } ?: "—")
            Stat("Moonset", details.first.second?.let { Summary.timeLabel(b, it, is24h) } ?: "—")
            Stat("Distance", dist)
        }
       }
       // Moon lover details rise from just above the buttons over the moon and its stats. They
       // never cover the buttons or the timeline below, and nothing moves when they open.
       if (loreNight != null) LoreSheet(loreNight, b, open) { open = -1 }
      }
      // Moon lover buttons sit between the moon's stats and the timeline.
      if (loreNight != null) LoreChips(loreNight, open, Modifier.padding(top = 2.dp, bottom = 12.dp)) { open = if (open == it) -1 else it }
        MoonTimeline(b, now, offsetDays) { onOffset(it) }
        Box(Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.Center) {
            if (offsetDays >= 0.5f) {
                Text("Back to tonight", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).clickable { onOffset(0f) }
                        .padding(horizontal = 14.dp, vertical = 6.dp))
            } else Text("Slide to see the moon on any night this month", color = TextFaint, fontSize = 12.sp)
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** A label over a value, centred (moonrise, moonset, distance). */
@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = TextDim, fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(top = 2.dp), textAlign = TextAlign.Center)
    }
}

/**
 * The next 30 nights as a plain timeline: tonight on the left, a month ahead on the right. Each
 * night's moon sits above the track so you can watch it wax and wane, and the four main phases
 * are marked below with their dates. Drag sideways or tap to preview a night; vertical swipes
 * pass straight through to the page.
 */
@Composable
private fun MoonTimeline(b: WeatherBundle, now: Long, offsetDays: Float, onPick: (Float) -> Unit) {
    val days = 30
    val phases = remember(now) { List(days) { Astronomy.moonIllumination(now + it * 86_400_000L).phase.toFloat() } }
    val marks = remember(now) {
        listOf(0.0 to "New", 0.25 to "First Q", 0.5 to "Full", 0.75 to "Last Q").flatMap { (ph, name) ->
            val first = Astronomy.nextPhase(now / 1000, ph)
            listOf(first, Astronomy.nextPhase(first + 86_400, ph)).map { t -> Triple(name, t, (t * 1000 - now) / 86_400_000f) }
        }.filter { it.third in 0f..(days - 0.5f) }.sortedBy { it.third }
    }
    val measurer = rememberTextMeasurer()
    val df = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    val sel = offsetDays.roundToInt().coerceIn(0, days - 1)
    /** The night under a touch at [x] on a track [w] wide. */
    fun dayAt(x: Float, w: Float) = (x / w * days - 0.5f).roundToInt().coerceIn(0, days - 1).toFloat()
    androidx.compose.foundation.layout.Spacer(
        Modifier.fillMaxWidth().height(104.dp).padding(horizontal = 18.dp)
            .pointerInput(now) { detectHorizontalDragGestures { change, _ -> change.consume(); onPick(dayAt(change.position.x, size.width.toFloat())) } }
            .pointerInput(now) { detectTapGestures { onPick(dayAt(it.x, size.width.toFloat())) } }
            .drawWithCache {
                val cell = size.width / days
                fun x(d: Float) = (d + 0.5f) * cell
                val stripY = 22.dp.toPx(); val trackY = 50.dp.toPx()
                val small = (cell * 0.82f).coerceAtMost(13.dp.toPx())
                val big = 26.dp.toPx()
                val nameStyle = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                val dateStyle = TextStyle(color = TextDim, fontSize = 10.sp)
                val labels = marks.map { (name, t, d) ->
                    Triple(measurer.measure(name, nameStyle), measurer.measure(df.format(Instant.ofEpochSecond(t).atZone(b.zone)), dateStyle), x(d))
                }
                val tonight = measurer.measure("Tonight", TextStyle(color = TextDim, fontSize = 10.sp))
                onDrawBehind {
                    // Each night's moon.
                    phases.forEachIndexed { d, ph ->
                        if (d == sel) return@forEachIndexed
                        val img = MoonRender.disc(ph.coerceIn(0.001f, 0.999f), small.toInt())
                        drawCircle(Color(0xFF0A0E19).copy(alpha = 0.7f), small / 2f - 0.5f, Offset(x(d.toFloat()), stripY))
                        drawImage(img, topLeft = Offset(x(d.toFloat()) - img.width / 2f, stripY - img.height / 2f))
                    }
                    // Track with a tick per night and a taller one each week.
                    drawLine(Color.White.copy(alpha = 0.22f), Offset(x(0f), trackY), Offset(x(days - 1f), trackY), 2.dp.toPx(), StrokeCap.Round)
                    for (d in 0 until days) {
                        val h = if (d % 7 == 0) 5.dp.toPx() else 2.5.dp.toPx()
                        drawLine(Color.White.copy(alpha = if (d % 7 == 0) 0.45f else 0.25f), Offset(x(d.toFloat()), trackY - h), Offset(x(d.toFloat()), trackY + h), 1.dp.toPx())
                    }
                    // Main phases, with their dates.
                    labels.forEach { (n, dt, cx) ->
                        drawCircle(Color(0xFFFFE9B0), 3.dp.toPx(), Offset(cx, trackY))
                        val nx = (cx - n.size.width / 2f).coerceIn(0f, size.width - n.size.width)
                        val dx = (cx - dt.size.width / 2f).coerceIn(0f, size.width - dt.size.width)
                        drawText(n, topLeft = Offset(nx, trackY + 10.dp.toPx()))
                        drawText(dt, topLeft = Offset(dx, trackY + 10.dp.toPx() + n.size.height))
                    }
                    val firstLeft = labels.firstOrNull()?.let { (n, _, cx) -> (cx - n.size.width / 2f).coerceAtLeast(0f) } ?: size.width
                    if (firstLeft > tonight.size.width + 8.dp.toPx()) drawText(tonight, topLeft = Offset(0f, trackY + 10.dp.toPx()))
                    // The selected night: a larger moon over the strip and a thumb on the track.
                    val sx = x(sel.toFloat())
                    drawLine(Color.White.copy(alpha = 0.5f), Offset(sx, stripY + big / 2f), Offset(sx, trackY), 1.dp.toPx())
                    drawCircle(Color(0xFF0A0E19).copy(alpha = 0.85f), big / 2f + 1.dp.toPx(), Offset(sx, stripY))
                    drawCircle(Color.White.copy(alpha = 0.6f), big / 2f + 1.dp.toPx(), Offset(sx, stripY), style = Stroke(1.dp.toPx()))
                    val img = MoonRender.disc(phases[sel].coerceIn(0.001f, 0.999f), big.toInt())
                    drawImage(img, topLeft = Offset(sx - img.width / 2f, stripY - img.height / 2f))
                    drawCircle(Color.Black.copy(alpha = 0.25f), 8.dp.toPx(), Offset(sx, trackY + 1.dp.toPx()))
                    drawCircle(Color.White, 7.dp.toPx(), Offset(sx, trackY))
                }
            }
    )
}

/** Everything the moon lover cards show for one night (see data/MoonLore.kt). */
class LoreNight(b: WeatherBundle, offsetDays: Float) {
    val day = offsetDays.roundToInt()
    private val ms = Clock.nowMs() + day * 86_400_000L
    private val ill = Astronomy.moonIllumination(ms)
    val name = MoonLore.moonName(ms, b.place.lat, b.zone)
    val phase = MoonLore.PHASES[MoonLore.phaseIndex(ill.phase)]
    val phaseName = Astronomy.phaseName(ill.phase)
    val sign = MoonLore.moonSign(ms)
    val wheel = MoonLore.nextSabbat(Instant.ofEpochMilli(ms).atZone(b.zone).toLocalDate(), b.place.lat)
}

/** The lore for the night [offsetDays] ahead, recomputed only when the night changes. */
@Composable
internal fun rememberLore(b: WeatherBundle, offsetDays: Float): LoreNight {
    val day = offsetDays.roundToInt()
    return remember(day, b.place.lat, b.place.lon) { LoreNight(b, offsetDays) }
}

private val LoreDate = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

/**
 * Moon lover, compact: one frosted bar split into four equal sections (Moon, Energy, Sign,
 * Wheel). Each shows a small symbol with a chevron, and its headline underneath, so every name
 * fits whole even in the narrow quarter. The open section is lit and its chevron flips. Text
 * here doesn't grow past 115% with the system font size, so the bar stays one tidy height.
 */
@Composable
private fun LoreChips(lore: LoreNight, open: Int, modifier: Modifier = Modifier, onTap: (Int) -> Unit) {
    val motion = LocalMotion.current
    // HAND-TUNING: the four sections: symbol, headline. \uFE0E keeps the symbols as plain text.
    val items = listOf(
        "\u263E\uFE0E" to lore.name.moon.name.removeSuffix(" Moon"),
        "\u2727\uFE0E" to lore.phase.keywords.substringBefore(" ·"),
        "${lore.sign.symbol}\uFE0E" to lore.sign.name,
        "\u263C\uFE0E" to lore.wheel.first.name,
    )
    val d = if (motion == Motion.OFF) 0 else 220
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceAtMost(1.15f)),
    ) {
        Row(
            modifier.padding(horizontal = 14.dp).fillMaxWidth().height(54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            items.forEachIndexed { i, (symbol, value) ->
                val sel = open == i
                val bg by androidx.compose.animation.animateColorAsState(
                    Color.White.copy(alpha = if (sel) 0.2f else 0f), androidx.compose.animation.core.tween(d), label = "segBg$i")
                val turn by androidx.compose.animation.core.animateFloatAsState(if (sel) 180f else 0f, androidx.compose.animation.core.tween(d), label = "segChev$i")
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(15.dp)).background(bg).clickable { onTap(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(symbol, color = Color(0xFFFFE9B0), fontSize = 13.sp, lineHeight = 14.sp)
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp, null,
                            tint = Color.White.copy(alpha = if (sel) 0.95f else 0.45f),
                            modifier = Modifier.padding(start = 1.dp).size(14.dp).graphicsLayer { rotationZ = turn })
                    }
                    Text(value, color = Color.White.copy(alpha = if (sel) 1f else 0.88f), fontSize = 13.sp, lineHeight = 15.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
}

/**
 * The open section's details: a frosted card that rises from just above the buttons over the
 * moon. It overlays the moon rather than pushing anything, so the page keeps its height. Tapping
 * the moon around it closes it. Long sections scroll inside the card.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.LoreSheet(lore: LoreNight, b: WeatherBundle, open: Int, onClose: () -> Unit) {
    val motion = LocalMotion.current
    val d = if (motion == Motion.OFF) 0 else 320
    // Remember the last section so the card keeps its content while it slides away.
    var shown by remember { mutableStateOf(open.coerceAtLeast(0)) }
    if (open >= 0) shown = open
    // Tapping anywhere on the moon around the panel closes it. (No dimming: a dark box over the
    // whole area read as a frame around the panel.)
    if (open >= 0) Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null, onClick = onClose))
    androidx.compose.animation.AnimatedVisibility(
        visible = open >= 0,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(d, easing = EaseOutSmooth)) { it / 3 } +
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(d)),
        exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(d * 2 / 3)) { it / 4 } +
            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(d * 2 / 3)),
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 8.dp)) {
            val cap = maxHeight * 0.9f
            androidx.compose.animation.Crossfade(shown, animationSpec = androidx.compose.animation.core.tween(d / 2), label = "loreSection") { i ->
                // A deep night-blue panel rather than see-through glass: it sits over the moon's
                // text, so it has to be solid enough to read on.
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF111C36)).border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                        .heightIn(max = cap).verticalScroll(androidx.compose.foundation.rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Column {
                        when (i) {
                            0 -> LoreMoon(lore, b)
                            1 -> LoreEnergy(lore)
                            2 -> LoreSign(lore)
                            else -> LoreWheel(lore)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The "This moon" section: the month's moon name, its other name, when it's full, and its
 * theme, crystal, herb and colour.
 */
@Composable
private fun LoreMoon(lore: LoreNight, b: WeatherBundle) {
    val m = lore.name.moon
    CardTitle("This moon")
    Text(m.name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light)
    Text("Also called the ${m.also}", color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    Text("Full on ${LoreDate.format(Instant.ofEpochSecond(lore.name.fullAt).atZone(b.zone))}", color = TextDim, fontSize = 13.sp)
    val badges = listOfNotNull(
        "Blue moon".takeIf { lore.name.blue },
        "Supermoon".takeIf { lore.name.supermoon },
        "Micromoon".takeIf { lore.name.micromoon },
    )
    if (badges.isNotEmpty()) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        badges.forEach {
            Text(it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp))
        }
    }
    Text(m.theme, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
    // Label on the left, value on the right, one per line, so long values wrap neatly.
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        listOf("Crystal" to m.crystal, "Herb" to m.herb, "Colour" to m.colour).forEachIndexed { i, (label, value) ->
            if (i > 0) androidx.compose.foundation.layout.Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                Text(label, color = TextDim, fontSize = 14.sp, modifier = Modifier.width(84.dp))
                Text(value, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            }
        }
    }
}

/** The "Energy" section: what the phase means and a small ritual to try. */
@Composable
private fun LoreEnergy(lore: LoreNight) {
    CardTitle(if (lore.day == 0) "Tonight's energy" else "Energy that night")
    Text(lore.phaseName, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
    Text(lore.phase.keywords, color = Color(0xFFFFE9B0), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    Text(lore.phase.energy, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp))
    Text("Try this", color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
    Text(lore.phase.ritual, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
}

/** The "Sign" section: the zodiac sign the moon is in and its mood. */
@Composable
private fun LoreSign(lore: LoreNight) {
    CardTitle("Moon sign")
    // \uFE0E asks for the plain text glyph rather than a coloured emoji tile.
    Text("${lore.sign.symbol}\uFE0E  Moon in ${lore.sign.name}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
    Text("The mood leans ${lore.sign.mood}.", color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
}

/** The "Wheel" section: the next festival on the Wheel of the Year, when it is, and ideas for it. */
@Composable
private fun LoreWheel(lore: LoreNight) {
    val (sabbat, date, days) = lore.wheel
    CardTitle("Wheel of the Year")
    Text(sabbat.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
    Text("${sabbat.season} · ${LoreDate.format(date)} · " + when (days) { 0L -> "today"; 1L -> "tomorrow"; else -> "in $days days" },
        color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    Text(sabbat.about, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp))
    Text("Ideas", color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
    Text(sabbat.ideas, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
}

/**
 * The moon view opened from the Moon card when Moon mode is off. One screen, no scrolling: a
 * starry sky, the moon with its stats and timeline, and (with Moon lover on) the row of lore
 * sections under the timeline.
 */
@Composable
fun MoonScreen(b: WeatherBundle, settings: io.github.lionblaze55.aquilo.data.AppSettings, onBack: () -> Unit) {
    var offset by remember { mutableStateOf(0f) }
    Box(Modifier.fillMaxSize()) {
        WeatherBackground(io.github.lionblaze55.aquilo.data.Sky.CLEAR, night = true, golden = false, animated = settings.animatedBackground, sunAlt = -18f)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                androidx.compose.material3.IconButton(onClick = onBack) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                }
                Text("Moon · ${b.place.name}", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    modifier = Modifier.weight(1f))
            }
            MoonHero(b, settings.distUnit, Dp.Unspecified, offset, { offset = it }, Modifier.weight(1f), insetTop = false, daylight = 0f,
                lore = settings.moonLover)
        }
    }
}

