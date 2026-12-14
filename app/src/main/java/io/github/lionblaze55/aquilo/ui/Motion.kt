/*
 * The animation level in effect (Full, Reduced or Off), including the system "remove animations"
 * setting, plus the shared easing curve.
 */
package io.github.lionblaze55.aquilo.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.lionblaze55.aquilo.data.Motion

/** Effective motion level for the UI (the user's setting, forced Off by the system's "Remove animations"). */
val LocalMotion = staticCompositionLocalOf { Motion.FULL }

/**
 * The motion level to use: the user's setting, lowered to Off when Android's "Remove animations"
 * accessibility option is on.
 */
fun effectiveMotion(ctx: Context, setting: Motion): Motion {
    val scale = runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)
    return if (scale == 0f) Motion.OFF else setting
}

/** Smooth deceleration curve used for transitions. */
val EaseOutSmooth = CubicBezierEasing(0.2f, 0f, 0f, 1f)
