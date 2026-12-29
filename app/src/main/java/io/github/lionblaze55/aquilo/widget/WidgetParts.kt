/*
 * What widgets are made of: their data, colours and background, and the rows they share.
 */
package io.github.lionblaze55.aquilo.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.lionblaze55.aquilo.AquiloApp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.DailyPoint
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.IconKind
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.allPlaces
import io.github.lionblaze55.aquilo.data.primaryPlace
import io.github.lionblaze55.aquilo.ui.WeatherIconPainter
import io.github.lionblaze55.aquilo.ui.dayLabel
import io.github.lionblaze55.aquilo.ui.sky.palette
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

/** Text colour on dark and weather backgrounds. */
internal val WhiteText = ColorProvider(Color.White)

/** Text colour on the white background. */
internal val DarkText = ColorProvider(Color(0xFF111111))

/** Everything a widget needs to draw: the weather, formatting, its background bitmap and colours. */
internal class WidgetData(
    val b: WeatherBundle,
    val f: Fmt,
    val is24h: Boolean,
    val bg: Bitmap?,
    val text: ColorProvider,
    val dim: ColorProvider,
)

/** Reads a widget's settings and stored forecast. Null when there's no place or no forecast yet. */
internal fun load(ctx: Context, appWidgetId: Int, size: DpSize): WidgetData? {
    val settings = WidgetPrefs.get(ctx, appWidgetId)
    val place = settings.placeId?.let { id -> allPlaces().firstOrNull { it.id == id } } ?: primaryPlace() ?: return null
    val b = AquiloApp.repo.cached(place) ?: return null
    // "Now" in the stored forecast is moved on to the current hour.
    return widgetData(ctx, b.copy(current = b.currentNow()), AquiloApp.settings.value, settings, size)
}

/** Puts together what a widget of this [size] needs, with text colours that suit its background. */
internal fun widgetData(ctx: Context, b: WeatherBundle, app: AppSettings, widget: WidgetConfig, size: DpSize): WidgetData {
    val light = widget.bg == WidgetBg.LIGHT && widget.opacity >= 40
    return WidgetData(
        b = b, f = Fmt(app), is24h = DateFormat.is24HourFormat(ctx),
        bg = backgroundBitmap(b, widget, size),
        text = if (light) DarkText else WhiteText,
        dim = ColorProvider(if (light) Color(0xFF6B6B6B) else Color.White.copy(alpha = 0.78f)),
    )
}

/**
 * The widget's background picture, drawn at the widget's real aspect ratio.
 *
 * On Android 12+ it's a plain rectangle: [BaseWidget.Frame] marks it as the widget background, so
 * the launcher clips it with its own corner radius (the same curve it uses for its outline and for
 * other apps' widgets). Older systems don't clip widgets, so there the corners are baked in.
 */
internal fun backgroundBitmap(b: WeatherBundle, cfg: WidgetConfig, size: DpSize): Bitmap? {
    val colors = when (cfg.bg) {
        WidgetBg.WEATHER -> b.palette().gradient.map { it.toArgb() }.toIntArray()
        WidgetBg.LIGHT -> intArrayOf(0xFFFCFCFC.toInt(), 0xFFFCFCFC.toInt())
        WidgetBg.DARK -> intArrayOf(0xFF1C1C1E.toInt(), 0xFF1C1C1E.toInt())
        WidgetBg.NONE -> return null
    }
    val scale = 1.5f
    val w = (size.width.value * scale).toInt().coerceIn(60, 900)
    val h = (size.height.value * scale).toInt().coerceIn(40, 900)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, w * 0.35f, h.toFloat(), colors, null, Shader.TileMode.CLAMP)
    paint.alpha = cfg.opacity.coerceIn(0, 100) * 255 / 100
    val corner = if (Build.VERSION.SDK_INT >= 31) 0f else 24f * scale
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), corner, corner, paint)
    return bitmap
}

/** A weather icon as a widget image. */
internal fun icon(kind: IconKind, px: Int = 144) = ImageProvider(WeatherIconPainter.bitmap(kind, px))

/** Text style for widgets, in the widget's text colours. */
internal fun WidgetData.st(size: Int, weight: FontWeight = FontWeight.Normal, dim: Boolean = false, align: TextAlign = TextAlign.Start) =
    TextStyle(color = if (dim) this.dim else text, fontSize = size.sp, fontWeight = weight, textAlign = align)

/** Drawn symbols, kept for each colour. */
private val symbols = HashMap<Pair<String, Int>, Bitmap>()

/** The colour of a widget's text, for symbols drawn next to it. */
private val WidgetData.textColour: Int get() = if (text == WhiteText) android.graphics.Color.WHITE else 0xFF111111.toInt()

/** A location pin in the text colour. */
private fun pin(d: WidgetData): Bitmap = symbol("pin", 48, d.textColour) { canvas, paint ->
    canvas.drawPath(Path().apply {
        addCircle(24f, 18f, 13f, Path.Direction.CW)
        moveTo(13.5f, 25f); lineTo(24f, 44f); lineTo(34.5f, 25f); close()
    }, paint)
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    canvas.drawCircle(24f, 18f, 5f, paint)
}

/** A small filled arrow in the text colour. */
internal fun arrow(d: WidgetData): Bitmap = symbol("arrow", 40, d.textColour) { canvas, paint ->
    canvas.drawPath(Path().apply { moveTo(36f, 4f); lineTo(4f, 18f); lineTo(19f, 21f); lineTo(22f, 36f); close() }, paint)
}

/** Draws a symbol once per colour. */
private fun symbol(name: String, size: Int, color: Int, draw: (Canvas, Paint) -> Unit): Bitmap = synchronized(symbols) {
    symbols.getOrPut(name to color) {
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }) }
    }
}

/** Location name, with a pin for the current location. */
@Composable
internal fun PlaceLabel(d: WidgetData, size: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (d.b.place.isCurrent) {
            Image(ImageProvider(pin(d)), "Current location",
                GlanceModifier.size((size * 0.95).dp).padding(end = 3.dp))
        }
        Text(d.b.place.name, style = d.st(size, FontWeight.Medium), maxLines = 1)
    }
}

/** When the weather was last updated; tap to refresh. */
@Composable
internal fun UpdatedTime(d: WidgetData, short: Boolean = false) {
    val label = when {
        WidgetUpdater.updating -> "Updating…"
        short -> "↻"
        else -> "↻ ${Summary.timeLabel(d.b, d.b.fetchedAt / 1000, d.is24h)}"
    }
    Text(label, style = d.st(11, dim = true, align = TextAlign.End),
        modifier = GlanceModifier.clickable(actionRunCallback<RefreshCallback>()).padding(start = 10.dp, top = 4.dp, bottom = 4.dp))
}

/** Location + condition on the left, big temperature + icon on the right (forecast widget header). */
@Composable
internal fun Header(d: WidgetData, big: Int) {
    val b = d.b
    val c = b.current
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            PlaceLabel(d, 15)
            Text(Conditions.shortName(c.code, !b.isNightNow), style = d.st(13, dim = true), maxLines = 1)
            b.todayDaily?.let { Text("${d.f.temp(it.tMax)} / ${d.f.temp(it.tMin)}", style = d.st(13, dim = true)) }
        }
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(icon(Conditions.icon(c.code, !b.isNightNow)), null, GlanceModifier.size((big * 1.15).dp))
                Text(d.f.temp(c.temp), style = d.st(big), modifier = GlanceModifier.padding(start = 2.dp))
            }
            UpdatedTime(d)
        }
    }
}

/** The next [count] hours: time, icon and temperature in columns. */
@Composable
internal fun HourlyRow(d: WidgetData, count: Int) {
    val b = d.b
    val hours = b.hourly.drop(b.nowHourIndex + 1).take(count)
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        hours.forEach { h ->
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Summary.hourLabel(b, h.time, d.is24h), style = d.st(11, dim = true, align = TextAlign.Center), maxLines = 1)
                Image(icon(Conditions.icon(h.code, h.isDay), 96), null, GlanceModifier.size(28.dp).padding(vertical = 2.dp))
                Text(d.f.temp(h.temp), style = d.st(14, FontWeight.Medium, align = TextAlign.Center))
            }
        }
    }
}

/** The next [count] days: weekday, icon, high and low in columns. */
@Composable
internal fun DailyColumns(d: WidgetData, count: Int) {
    val b = d.b
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        b.forecastDays.take(count).forEach { day ->
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                val label = if (day.date == b.today) "Today" else day.date.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.getDefault())
                Text(label, style = d.st(12, dim = true, align = TextAlign.Center), maxLines = 1)
                Image(icon(Conditions.icon(day.allDayCode, true), 96), null, GlanceModifier.size(28.dp).padding(vertical = 2.dp))
                Text(d.f.temp(day.tMax), style = d.st(14, FontWeight.Medium, align = TextAlign.Center))
                Text(d.f.temp(day.tMin), style = d.st(12, dim = true, align = TextAlign.Center))
            }
        }
    }
}

/** One day in the 4×4 forecast widget: weekday, precipitation chance, day and night icons, high and low. */
@Composable
internal fun ColumnScope.DayRow(d: WidgetData, day: DailyPoint) {
    Row(GlanceModifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(dayLabel(d.b, day.date), style = d.st(14), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
        Text(if (day.precipProbMax >= 10) "${day.precipProbMax}%" else "",
            style = TextStyle(color = d.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End),
            modifier = GlanceModifier.width(40.dp))
        Image(icon(Conditions.icon(day.code, true), 96), null, GlanceModifier.size(26.dp).padding(horizontal = 2.dp))
        Image(icon(Conditions.icon(day.nightCode, false), 96), null, GlanceModifier.size(26.dp).padding(horizontal = 2.dp))
        Text(d.f.temp(day.tMax), style = d.st(14, FontWeight.Medium, align = TextAlign.End), modifier = GlanceModifier.width(40.dp))
        Text(d.f.temp(day.tMin), style = d.st(14, dim = true, align = TextAlign.End), modifier = GlanceModifier.width(40.dp))
    }
}
