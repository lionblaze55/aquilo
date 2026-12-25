/*
 * Moon lover: a bar with four sections about tonight's moon. What they say is in data/MoonLore.kt.
 */
package io.github.lionblaze55.aquilo.ui.moon

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.Astronomy
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.MoonLore
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.CardTitle
import io.github.lionblaze55.aquilo.ui.EaseOutSmooth
import io.github.lionblaze55.aquilo.ui.LocalMotion
import io.github.lionblaze55.aquilo.ui.TextDim
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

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

/** "Fri, Dec 18". Made each time, since the phone's language can change while the app runs. */
private val loreDate get() = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

/**
 * Moon lover, compact: one frosted bar split into four equal sections (Moon, Energy, Sign,
 * Wheel). Each shows a small symbol with a chevron, and its headline underneath, so every name
 * fits whole even in the narrow quarter. The open section is lit and its chevron flips. Text
 * here doesn't grow past 115% with the system font size, so the bar stays one tidy height.
 */
@Composable
internal fun LoreChips(lore: LoreNight, open: Int, modifier: Modifier = Modifier, onTap: (Int) -> Unit) {
    val motion = LocalMotion.current
    // HAND-TUNING: the four sections: symbol, headline. \uFE0E keeps the symbols as plain text.
    val items = listOf(
        "\u263E\uFE0E" to lore.name.moon.name.removeSuffix(" Moon"),
        "\u2727\uFE0E" to lore.phase.keywords.substringBefore(" ·"),
        "${lore.sign.symbol}\uFE0E" to lore.sign.name,
        "\u263C\uFE0E" to lore.wheel.first.name,
    )
    val d = if (motion == Motion.OFF) 0 else 220
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f)),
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
                val bg by animateColorAsState(
                    Color.White.copy(alpha = if (sel) 0.2f else 0f), tween(d), label = "segBg$i")
                val turn by animateFloatAsState(if (sel) 180f else 0f, tween(d), label = "segChev$i")
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(15.dp)).background(bg).clickable { onTap(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(symbol, color = Color(0xFFFFE9B0), fontSize = 13.sp, lineHeight = 14.sp)
                        Icon(Icons.Filled.KeyboardArrowUp, null,
                            tint = Color.White.copy(alpha = if (sel) 0.95f else 0.45f),
                            modifier = Modifier.padding(start = 1.dp).size(14.dp).graphicsLayer { rotationZ = turn })
                    }
                    Text(value, color = Color.White.copy(alpha = if (sel) 1f else 0.88f), fontSize = 13.sp, lineHeight = 15.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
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
internal fun BoxScope.LoreSheet(lore: LoreNight, b: WeatherBundle, open: Int, onClose: () -> Unit) {
    val motion = LocalMotion.current
    val d = if (motion == Motion.OFF) 0 else 320
    // Remember the last section so the card keeps its content while it slides away.
    var shown by remember { mutableStateOf(open.coerceAtLeast(0)) }
    if (open >= 0) shown = open
    // Tapping anywhere on the moon around the panel closes it. (No dimming: a dark box over the
    // whole area read as a frame around the panel.)
    if (open >= 0) Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null, onClick = onClose))
    AnimatedVisibility(
        visible = open >= 0,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(tween(d, easing = EaseOutSmooth)) { it / 3 } +
            fadeIn(tween(d)),
        exit = slideOutVertically(tween(d * 2 / 3)) { it / 4 } +
            fadeOut(tween(d * 2 / 3)),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 8.dp)) {
            val cap = maxHeight * 0.9f
            Crossfade(shown, animationSpec = tween(d / 2), label = "loreSection") { i ->
                // A deep night-blue panel rather than see-through glass: it sits over the moon's
                // text, so it has to be solid enough to read on.
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF111C36)).border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                        .heightIn(max = cap).verticalScroll(rememberScrollState())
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
    Text("Full on ${loreDate.format(Instant.ofEpochSecond(lore.name.fullAt).atZone(b.zone))}", color = TextDim, fontSize = 13.sp)
    val badges = listOfNotNull(
        "Blue moon".takeIf { lore.name.blue },
        "Supermoon".takeIf { lore.name.supermoon },
        "Micromoon".takeIf { lore.name.micromoon },
    )
    if (badges.isNotEmpty()) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        badges.forEach {
            Text(it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 10.dp,
                    vertical = 4.dp))
        }
    }
    Text(m.theme, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
    // Label on the left, value on the right, one per line, so long values wrap neatly.
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        listOf("Crystal" to m.crystal, "Herb" to m.herb, "Colour" to m.colour).forEachIndexed { i, (label, value) ->
            if (i > 0) Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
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
    Text("${sabbat.season} · ${loreDate.format(date)} · " + when (days) { 0L -> "today"; 1L -> "tomorrow"; else -> "in $days days" },
        color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    Text(sabbat.about, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp))
    Text("Ideas", color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
    Text(sabbat.ideas, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
}
