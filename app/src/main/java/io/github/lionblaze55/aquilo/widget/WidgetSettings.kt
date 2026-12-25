/*
 * What someone chose for one widget: its place, background and opacity.
 */
package io.github.lionblaze55.aquilo.widget

import android.content.Context

/** Widget background choices in the widget settings. */
enum class WidgetBg(val label: String) { WEATHER("Weather colours"), LIGHT("White"), DARK("Black"), NONE("Transparent") }

/** One widget's settings: which place (null = the first place), background and opacity (0–100). */
data class WidgetConfig(val placeId: String?, val bg: WidgetBg, val opacity: Int)

/** Per-widget settings, stored by app widget id. */
object WidgetPrefs {
    /** The widget settings file. */
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    /** Settings for widget [id], with defaults if it hasn't been set up. */
    fun get(ctx: Context, id: Int): WidgetConfig {
        val p = prefs(ctx)
        return WidgetConfig(
            placeId = p.getString("loc_$id", null),
            bg = WidgetBg.values().firstOrNull { it.name == p.getString("bg_$id", null) } ?: WidgetBg.WEATHER,
            opacity = p.getInt("alpha_$id", 100),
        )
    }

    /** Saves settings for widget [id]. */
    fun set(ctx: Context, id: Int, c: WidgetConfig) {
        prefs(ctx).edit().putString("loc_$id", c.placeId).putString("bg_$id", c.bg.name).putInt("alpha_$id", c.opacity).apply()
    }
}
