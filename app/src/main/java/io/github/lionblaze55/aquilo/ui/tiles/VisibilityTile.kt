/*
 * Visibility: how far you can see.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle

/** Visibility. See [TileInfo] for what each part is. */
internal object VisibilityTile : TileInfo {
    override val about = "Visibility is how far away you can clearly make out things like buildings and hills. " +
        "Fog, mist, haze, rain and snow all bring it down."

    override fun hasValue(h: HourlyPoint) = !h.visibility.isNaN() && h.visibility > 0

    @Composable
    override fun ColumnScope.GridTile(b: WeatherBundle, f: Fmt) {
        val metres = b.current.visibility
        if (metres.isNaN()) BigValue("--") else BigValue(f.distValue(metres), f.s.distUnit.label)
        Footnote(Summary.visibilityText(metres))
    }

    override fun page(today: Today): Page {
        val f = today.format; val hours = today.hours
        val worst = hours.minBy { it.visibility }
        return Page(
            Series(today.times, hours.map { it.visibility / 1000 }, lo = 0.0, hi = maxOf(20.0, hours.maxOf { it.visibility } / 1000 * 1.05),
                color = { Color(0xFFD7E3F0) }, axis = { f.distValue(it * 1000) }),
            value = { f.distValue(today.hour(it).visibility) }, unit = { f.s.distUnit.label },
            sub = { Summary.visibilityText(today.hour(it).visibility).removeSuffix(".") },
            summary = if (worst.visibility >= 10000) "Clear all day, with at least ${f.dist(worst.visibility)} of visibility."
            else "Lowest around ${today.clock(worst.time)} at ${f.dist(worst.visibility)}. ${Summary.visibilityText(worst.visibility)}",
        )
    }

    @Composable
    override fun Extras(today: Today, page: Page, at: Int) {
        val f = today.format
        ScaleCard("Visibility scale", listOf(
            Level(Color(0xFFE9F2FB), "${f.dist(20000.0)}+  Very clear", "You can see far into the distance."),
            Level(Color(0xFFC6D6E8), "${f.dist(10000.0)}+  Clear", "Distant hills may look a little soft."),
            Level(Color(0xFFA2B3C6), "${f.dist(4000.0)}+  Hazy", "Far-off things fade into haze."),
            Level(Color(0xFF7E8EA1), "${f.dist(1000.0)}+  Poor", "Take care on the road."),
            Level(Color(0xFF5B697A), "Under ${f.dist(1000.0)}  Fog", "Drive slowly with lights on."),
        ), today.hour(at).visibility.let { v -> when { v >= 20000 -> 0; v >= 10000 -> 1; v >= 4000 -> 2; v >= 1000 -> 3; else -> 4 } })
    }
}
