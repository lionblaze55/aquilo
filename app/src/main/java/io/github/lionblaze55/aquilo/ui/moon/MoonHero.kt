/*
 * The big moon at the top of Moon mode, and the moon view that opens from the Moon card.
 *
 *   MoonTimeline.kt  the next 30 nights
 *   MoonLoverBar.kt  Moon lover's four sections
 *   ui/sky           draws the moon itself
 */
package io.github.lionblaze55.aquilo.ui.moon

import android.text.format.DateFormat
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Astronomy
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.DistUnit
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.Sky
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.EaseOutSmooth
import io.github.lionblaze55.aquilo.ui.HeaderShadow
import io.github.lionblaze55.aquilo.ui.LocalMotion
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.TextFaint
import io.github.lionblaze55.aquilo.ui.home.NIGHT_SUN_ALT
import io.github.lionblaze55.aquilo.ui.sky.WeatherBackground
import io.github.lionblaze55.aquilo.ui.sky.drawRealMoon
import io.github.lionblaze55.aquilo.ui.sky.moonDaylight
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Days from one new moon to the next. */
private const val SYNODIC_DAYS = 29.530588

/**
 * The big moon: how it looks on the chosen night, its phase and rise times, and the timeline. With
 * [lore] it also has Moon lover's bar. [offsetDays] is the chosen night (0 = tonight).
 */
@Composable
fun MoonHero(
    b: WeatherBundle, distUnit: DistUnit,
    /** Dp.Unspecified fills whatever room there is. */
    height: Dp,
    offsetDays: Float, onOffset: (Float) -> Unit,
    modifier: Modifier = Modifier,
    /** Leaves room for the status bar and the place's name. */
    insetTop: Boolean = true,
    /** Night (0) or day (1). Null works it out from the sun at the place. */
    daylight: Float? = null,
    lore: Boolean = false,
    /** Which lore section starts open, for screenshots (-1 = none). */
    loreOpen: Int = -1,
) {
    val now = remember { Clock.nowMs() }
    val night = remember(b, now, offsetDays.roundToInt()) { MoonNight(b, now, offsetDays.roundToInt()) }
    val lookDay = daylight ?: remember(night, now / 60_000) { moonDaylight(night.ms, b.place.lat, b.place.lon) }
    // Moon lover: the open section slides up over the moon, so nothing else moves.
    var open by rememberSaveable { mutableIntStateOf(if (lore) loreOpen else -1) }
    val loreNight = if (lore) rememberLore(b, offsetDays) else null

    Column(
        modifier.fillMaxWidth().then(if (height != Dp.Unspecified) Modifier.height(height) else Modifier.fillMaxHeight())
            .then(if (insetTop) Modifier.statusBarsPadding().padding(top = 44.dp) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(night.title, color = TextDim, fontSize = 14.sp, maxLines = 1)
                Moon(now, offsetDays, lookDay, Modifier.weight(1f).fillMaxWidth())
                MoonFacts(night, distUnit)
            }
            if (loreNight != null) LoreSheet(loreNight, b, open) { open = -1 }
        }
        if (loreNight != null) LoreChips(loreNight, open, Modifier.padding(top = 2.dp, bottom = 12.dp)) { open = if (open == it) -1 else it }
        MoonTimeline(b, now, offsetDays, onOffset)
        Box(Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.Center) {
            if (offsetDays < 0.5f) Text("Slide to see the moon on any night this month", color = TextFaint, fontSize = 12.sp)
            else Text("Back to tonight", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).clickable { onOffset(0f) }
                    .padding(horizontal = 14.dp, vertical = 6.dp))
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** The moon at a place, [days] nights from tonight. */
private class MoonNight(val b: WeatherBundle, now: Long, days: Int) {
    val ms = now + days * 86_400_000L
    private val date = Instant.ofEpochMilli(ms).atZone(b.zone).toLocalDate()
    private val riseAndSet = Astronomy.moonTimes(date.atStartOfDay(b.zone).toEpochSecond(), b.place.lat, b.place.lon)
    val illumination = Astronomy.moonIllumination(ms)
    val rise = riseAndSet.first
    val set = riseAndSet.second
    val distanceKm = Astronomy.moonDistanceKm(ms)
    val title = when (days) {
        0 -> "Tonight's moon · ${b.place.name}"
        1 -> "${format(date)} · tomorrow"
        else -> "${format(date)} · in $days days"
    }

    /** "Fri, Dec 18" */
    private fun format(date: LocalDate) = date.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
}

/** The moon itself. It sweeps from new to tonight's phase at first and follows the timeline after that. */
@Composable
private fun Moon(now: Long, offsetDays: Float, daylight: Float, modifier: Modifier) {
    val motion = LocalMotion.current
    val tonight = remember(now) { Astronomy.moonIllumination(now).phase.toFloat() }
    val target = (tonight + offsetDays / SYNODIC_DAYS.toFloat()) % 1f
    val phase = remember { Animatable(if (motion == Motion.OFF) tonight else 0.001f) }
    var opening by remember { mutableStateOf(true) }
    LaunchedEffect(target) {
        when {
            motion == Motion.OFF -> phase.snapTo(target)
            opening && offsetDays == 0f -> phase.animateTo(tonight, tween(if (motion == Motion.FULL) 1900 else 700, easing = EaseOutSmooth))
            else -> phase.animateTo(target, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
        }
        opening = false
    }
    val glow by swing(0.85f, 1f, 4200, still = 1f)
    val tilt by swing(-3f, 3f, 16000, still = 0f)
    Box(modifier, contentAlignment = Alignment.Center) {
        // Takes whatever height is left, up to 360 dp, so everything fits without scrolling.
        Canvas(Modifier.sizeIn(maxWidth = 360.dp, maxHeight = 360.dp).fillMaxHeight().aspectRatio(1f)) {
            val r = size.minDimension * 0.42f
            // A soft dark pool behind the moon at night. By day it sits straight on the blue.
            val pool = (r * 1.9f).coerceAtMost(size.width / 2f)
            if (daylight < 0.99f) {
                drawCircle(Brush.radialGradient(listOf(Color(0x66000814).copy(alpha = 0.4f * (1f - daylight)), Color.Transparent), center,
                    pool), pool, center)
            }
            drawRealMoon(phase.value, center, r, glow, tilt, quick = phase.isRunning, daylight = daylight)
        }
    }
}

/** A value that slowly swings between [from] and [to] with full animations, or stays [still]. */
@Composable
private fun swing(from: Float, to: Float, ms: Int, still: Float): State<Float> =
    if (LocalMotion.current != Motion.FULL) remember { mutableFloatStateOf(still) }
    else rememberInfiniteTransition(label = "moon")
        .animateFloat(from, to, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Reverse), label = "swing")

/** The phase's name and how full it is, and when the moon rises and sets and how far it is. */
@Composable
private fun MoonFacts(night: MoonNight, distUnit: DistUnit) {
    val is24h = DateFormat.is24HourFormat(LocalContext.current)
    val moon = night.illumination
    val distance = if (distUnit == DistUnit.MI) night.distanceKm / 1.609344 else night.distanceKm
    Text(Astronomy.phaseName(moon.phase), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Light,
        style = TextStyle(shadow = HeaderShadow))
    Text("${(moon.fraction * 100).roundToInt()}% illuminated · ${"%.1f".format(moon.phase * SYNODIC_DAYS)} days old",
        color = TextDim, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Stat("Moonrise", night.rise?.let { Summary.timeLabel(night.b, it, is24h) } ?: "—")
        Stat("Moonset", night.set?.let { Summary.timeLabel(night.b, it, is24h) } ?: "—")
        Stat("Distance", "${"%,d".format(distance.roundToInt())} ${distUnit.label}")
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
 * The moon view opened from the Moon card when Moon mode is off. One screen, no scrolling: a
 * starry sky, the moon with its stats and timeline, and (with Moon lover on) the row of lore
 * sections under the timeline.
 */
@Composable
fun MoonScreen(b: WeatherBundle, settings: AppSettings, onBack: () -> Unit) {
    var offset by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize()) {
        WeatherBackground(Sky.CLEAR, night = true, golden = false, animated = settings.animatedBackground, sunAlt = NIGHT_SUN_ALT)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                }
                Text("Moon · ${b.place.name}", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    modifier = Modifier.weight(1f))
            }
            MoonHero(b, settings.distUnit, Dp.Unspecified, offset, { offset = it }, Modifier.weight(1f), insetTop = false, daylight = 0f,
                lore = settings.moonLover)
        }
    }
}
