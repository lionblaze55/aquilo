/*
 * The home screen widgets. Each has a class that draws it and a receiver that Android knows it by, so
 * don't rename the receivers: widgets people already placed would disappear.
 *
 * To add one, see "Add a widget" in docs/Recipes.md.
 */
package io.github.lionblaze55.aquilo.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import io.github.lionblaze55.aquilo.data.Conditions

/** Every widget. A new one has to be added here, or it won't be redrawn. */
internal val AllWidgets: List<BaseWidget> =
    listOf(MiniWidget(), CompactWidget(), SummaryWidget(), StripWidget(), WideWidget(), DailyWidget(), ForecastWidget())

/**
 * 1×1: the weather icon and the temperature. The place name appears once it's made big enough
 * to fit.
 */
class MiniWidget : BaseWidget() {
    @Composable
    override fun Body(d: WidgetData) {
        val b = d.b
        val c = b.current
        val size = LocalSize.current
        val side = minOf(size.width, size.height)
        Column(
            GlanceModifier.fillMaxSize().padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(icon(Conditions.icon(c.code, !b.isNightNow)), null, GlanceModifier.size((side.value * 0.4f).coerceIn(22f, 56f).dp))
            Text(d.f.temp(c.temp), style = d.st((side.value * 0.24f).coerceIn(14f, 30f).toInt()))
            if (size.height >= 100.dp) Text(b.place.name, style = d.st(11, dim = true), maxLines = 1)
        }
    }
}

/** Registers the 1×1 widget with Android. */
class MiniWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = MiniWidget() }

/** 2×2: icon and temperature on top, location and high/low below. */
class CompactWidget : BaseWidget() {
    @Composable
    override fun Body(d: WidgetData) {
        val b = d.b
        val c = b.current
        val small = LocalSize.current.height < 120.dp
        Column(GlanceModifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Image(icon(Conditions.icon(c.code, !b.isNightNow)), null, GlanceModifier.size(if (small) 34.dp else 44.dp))
                Spacer(GlanceModifier.defaultWeight())
                Text(d.f.temp(c.temp), style = d.st(if (small) 28 else 36))
            }
            Spacer(GlanceModifier.defaultWeight())
            PlaceLabel(d, 14)
            if (!small) Text(Conditions.shortName(c.code, !b.isNightNow), style = d.st(12, dim = true), maxLines = 1)
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                b.todayDaily?.let { Text("${d.f.temp(it.tMax)} / ${d.f.temp(it.tMin)}", style = d.st(12, dim = true), maxLines = 1) }
                Spacer(GlanceModifier.defaultWeight())
                // When it was last updated; tap to refresh. Just the symbol on a narrow widget.
                UpdatedTime(d, short = LocalSize.current.width < 150.dp)
            }
        }
    }
}

/** Registers the compact widget with Android. */
class CompactWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = CompactWidget() }

/**
 * 2×2 summary: place, a large temperature, then the condition and today's high and low tucked
 * into the bottom corner, over the live sky colours.
 */
class SummaryWidget : BaseWidget() {
    @Composable
    override fun Body(d: WidgetData) {
        val b = d.b
        val c = b.current
        val small = LocalSize.current.height < 130.dp
        Column(GlanceModifier.fillMaxSize().padding(start = 15.dp, end = 12.dp, top = 13.dp, bottom = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(b.place.name, style = d.st(15, FontWeight.Bold), maxLines = 1)
                if (b.place.isCurrent) Image(ImageProvider(arrow(d)),
                    "Current location", GlanceModifier.size(11.dp).padding(start = 3.dp))
            }
            Text(d.f.temp(c.temp), style = d.st(if (small) 34 else 44))
            Spacer(GlanceModifier.defaultWeight())
            if (!small) Image(icon(Conditions.icon(c.code, !b.isNightNow), 96), null, GlanceModifier.size(20.dp).padding(bottom = 2.dp))
            Text(Conditions.shortName(c.code, !b.isNightNow), style = d.st(13, FontWeight.Medium), maxLines = 1)
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                b.todayDaily?.let { Text("H:${d.f.temp(it.tMax)} L:${d.f.temp(it.tMin)}", style = d.st(13, FontWeight.Medium), maxLines = 1) }
                Spacer(GlanceModifier.defaultWeight())
                UpdatedTime(d, short = LocalSize.current.width < 150.dp)
            }
        }
    }
}

/** Registers the 2×2 summary widget with Android. */
class SummaryWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = SummaryWidget() }

/** 4×1: everything in one row. */
class StripWidget : BaseWidget() {
    @Composable
    override fun Body(d: WidgetData) {
        val b = d.b
        val c = b.current
        val tall = LocalSize.current.height >= 72.dp
        Row(GlanceModifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(icon(Conditions.icon(c.code, !b.isNightNow)), null, GlanceModifier.size(40.dp))
            Text(d.f.temp(c.temp), style = d.st(30), modifier = GlanceModifier.padding(start = 6.dp, end = 12.dp))
            Column(GlanceModifier.defaultWeight()) {
                PlaceLabel(d, 14)
                val name = Conditions.shortName(c.code, !b.isNightNow)
                val highLow = b.todayDaily?.let { "${d.f.temp(it.tMax)} / ${d.f.temp(it.tMin)}" }.orEmpty()
                // On one line these don't fit with large text, so it's only done when there's no room for two.
                (if (tall) listOf(name, highLow) else listOf("$name  $highLow")).forEach { Text(it, style = d.st(12, dim = true), maxLines = 1) }
            }
            if (LocalSize.current.width > 260.dp) UpdatedTime(d, short = !tall)
        }
    }
}

/** Registers the slim widget with Android. */
class StripWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = StripWidget() }

/** 4×2: header plus the next hours. */
class WideWidget : BaseWidget() {
    @Composable
    override fun Body(d: WidgetData) {
        val size = LocalSize.current
        Column(GlanceModifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Header(d, if (size.height < 140.dp) 30 else 38)
            if (size.height >= 140.dp) {
                Spacer(GlanceModifier.defaultWeight())
                HourlyRow(d, if (size.width < 280.dp) 5 else 6)
            }
        }
    }
}

/** Registers the wide widget with Android. */
class WideWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WideWidget() }

/** 4×2: header plus the next days side by side. */
class DailyWidget : BaseWidget() {
    @Composable
    override fun Body(d: WidgetData) {
        val size = LocalSize.current
        Column(GlanceModifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Header(d, if (size.height < 140.dp) 30 else 36)
            if (size.height >= 140.dp) {
                Spacer(GlanceModifier.defaultWeight())
                DailyColumns(d, if (size.width < 280.dp) 5 else 6)
            }
        }
    }
}

/** Registers the daily widget with Android. */
class DailyWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DailyWidget() }

/** 4×4: header, hourly row and a daily list. */
class ForecastWidget : BaseWidget() {
    @Composable
    override fun Body(d: WidgetData) {
        val b = d.b
        val size = LocalSize.current
        val dayRows = ((size.height.value - 178) / 32).toInt().coerceIn(0, 7)
        Column(GlanceModifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Header(d, 40)
            Spacer(GlanceModifier.height(10.dp))
            HourlyRow(d, if (size.width < 280.dp) 5 else 6)
            if (dayRows > 0) {
                Spacer(GlanceModifier.height(8.dp))
                b.forecastDays.take(dayRows).forEach { day -> DayRow(d, day) }
            }
        }
    }
}

/** Registers the forecast widget with Android. */
class ForecastWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = ForecastWidget() }
