/*
 * What scrolling does to a page: the header fades, the moon drifts away and the sky changes.
 */
package io.github.lionblaze55.aquilo.ui.home

import android.app.Activity
import android.os.Build
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.ui.LocalMotion
import kotlin.math.abs

/**
 * How far a page has scrolled and what that does. In Moon mode the moon comes first, [moonHeight]
 * pixels high, and the weather starts below it.
 */
@Stable
internal class PageScroll(val state: ScrollState, val moonMode: Boolean, val moonHeight: Float, gap: Float, val headerHeight: Float) {
    /** Where the weather starts. */
    val weatherStart = if (moonMode) moonHeight + gap else 0f

    /** How far the page has scrolled past its header (0..1). */
    val pastHeader by derivedStateOf { ((state.value - weatherStart) / (headerHeight * 0.6f)).coerceIn(0f, 1f) }

    /** How far the moon has scrolled away (0..1). */
    val moonGone by derivedStateOf { (state.value / moonHeight).coerceIn(0f, 1f) }

    /** How much of the moon's clear sky shows (0..1). It fades to the real sky as the weather comes up. */
    val moonSky by derivedStateOf {
        val fadeStart = moonHeight * 0.35f
        if (moonMode) 1f - ((state.value - fadeStart) / (weatherStart - fadeStart).coerceAtLeast(1f)).coerceIn(0f, 1f) else 0f
    }

    /** The moon lags behind the scroll, shrinks a little and dissolves as the weather rises over it. */
    fun GraphicsLayerScope.moveMoon() {
        // Fades each draw by itself. An offscreen layer would clip the moon's glow into a box.
        compositingStrategy = CompositingStrategy.ModulateAlpha
        val eased = moonGone * moonGone * (3f - 2f * moonGone)
        alpha = (1f - eased * 1.35f).coerceIn(0f, 1f)
        translationY = state.value.toFloat().coerceAtMost(moonHeight) * 0.45f
        scaleX = 1f - 0.1f * eased; scaleY = scaleX
    }

    /** The header fades out behind the cards. In Moon mode it first fades in as the moon leaves. */
    fun GraphicsLayerScope.moveHeader() {
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = if (moonMode && state.value < weatherStart) (moonGone * 1.6f - 0.3f).coerceIn(0f, 1f) else 1f - pastHeader * 0.9f
        if (!moonMode) translationY = state.value.toFloat().coerceAtMost(headerHeight) * 0.35f
    }
}

/** The scroll position for a page with a header of [headerHeight]. */
@Composable
internal fun rememberPageScroll(moonMode: Boolean, headerHeight: Dp): PageScroll {
    val state = rememberScrollState()
    val moonHeight = moonHeight()
    val density = LocalDensity.current
    return remember(moonMode, moonHeight, headerHeight,
        density) { with(density) { PageScroll(state, moonMode, moonHeight, 12.dp.toPx(), headerHeight.toPx()) } }
}

/** The moon fills the window down to the bottom bar, so its slider is near the bottom of the screen. */
@Composable
private fun moonHeight(): Float {
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val ctx = LocalContext.current
    val resources = LocalResources.current
    val window = remember(config) {
        if (ctx is Activity && Build.VERSION.SDK_INT >= 30) ctx.windowManager.currentWindowMetrics.bounds.height()
        else resources.displayMetrics.heightPixels
    }
    val navigationBar = WindowInsets.navigationBars.getBottom(density)
    return with(density) {
        // The bottom bar is 64 dp with its padding, plus a little air.
        val room = window - navigationBar - 70.dp.toPx()
        if (room > 300.dp.toPx()) room else (config.screenHeightDp * 0.86f).dp.toPx()
    }
}

/** How the page keeps moving after a flick. */
@Composable
internal fun rememberPageFling(scroll: PageScroll): FlingBehavior {
    val normal = ScrollableDefaults.flingBehavior()
    val motion = LocalMotion.current
    return remember(scroll, normal, motion) { if (scroll.moonMode) MoonFling(scroll, normal, motion) else normal }
}

/**
 * In Moon mode a flick that starts on the moon lands in one smooth movement, either back on the
 * moon or exactly at the start of the weather, never in between.
 */
private class MoonFling(private val scroll: PageScroll, private val normal: FlingBehavior, private val motion: Motion) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val from = scroll.state.value.toFloat()
        if (from >= scroll.weatherStart - 1f) return with(normal) { performFling(initialVelocity) }
        val toWeather = when {
            initialVelocity > 400f -> true
            initialVelocity < -400f -> false
            else -> from > scroll.moonHeight * 0.3f
        }
        val distance = if (toWeather) scroll.weatherStart - from else -from
        if (abs(distance) < 1f) return 0f
        if (motion == Motion.OFF) { scrollBy(distance); return 0f }
        var done = 0f
        AnimationState(0f, initialVelocity).animateTo(distance, spring(dampingRatio = 1f, stiffness = 220f)) {
            val step = value - done
            val moved = scrollBy(step)
            done += moved
            // Stop if the page can't move any further.
            if (abs(step - moved) > 0.5f) cancelAnimation()
        }
        return 0f
    }
}
