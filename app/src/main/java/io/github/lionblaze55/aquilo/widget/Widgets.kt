/*
 * Home-screen widgets (Glance): Weather 2×2, Weather summary 2×2, slim 4×1, hourly 4×2, daily 4×2
 * and forecast 4×4. To add one: a class extending BaseWidget, a receiver at the bottom of this file,
 * an xml in res/xml, a preview layout, a string and a <receiver> in the manifest.
 * Release builds need the Glance keep rules in proguard-rules.pro, or widgets fail to load.
 */
package io.github.lionblaze55.aquilo.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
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
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.lionblaze55.aquilo.AquiloApp
import io.github.lionblaze55.aquilo.MainActivity
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.DailyPoint
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.IconKind
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.allPlaces
import io.github.lionblaze55.aquilo.data.primaryPlace
import io.github.lionblaze55.aquilo.settings.action
import io.github.lionblaze55.aquilo.ui.WeatherIconPainter
import io.github.lionblaze55.aquilo.ui.dayLabel
import io.github.lionblaze55.aquilo.ui.radar.Frame
import io.github.lionblaze55.aquilo.ui.sky.palette
import io.github.lionblaze55.aquilo.work.Scheduler
import io.github.lionblaze55.aquilo.work.refreshEverything
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Redraws every placed widget with fresh settings and weather.
 *
 * Glance keeps a widget's content alive between updates and only redraws it when Glance state it
 * reads has changed. Our settings and weather live outside Glance, so each update bumps a revision
 * number in the widget's Glance state (read in BaseWidget.provideGlance); without that, saved
 * widget settings and new forecasts don't show until the launcher restarts.
 */
object WidgetUpdater {
    /** Until when (epoch ms) widgets show "Updating…" after their refresh button is tapped. */
    @Volatile var updatingUntil = 0L

    /** True while a refresh started from a widget is running. */
    val updating: Boolean get() = Clock.nowMs() < updatingUntil

    /** Redraws every Aquilo widget on the home screen with the latest weather and settings. */
    suspend fun updateAll(ctx: Context) {
        listOf(MiniWidget(), CompactWidget(), SummaryWidget(), StripWidget(), WideWidget(), DailyWidget(), ForecastWidget()).forEach { w ->
            runCatching { refresh(ctx, w) }
        }
    }

    /** Redraws every placed instance of one widget type, bumping its revision so Glance recomposes. */
    private suspend fun refresh(ctx: Context, widget: GlanceAppWidget) {
        GlanceAppWidgetManager(ctx).getGlanceIds(widget.javaClass).forEach { id ->
            updateAppWidgetState(ctx, id) { it[RevisionKey] = Clock.nowMs() }
            widget.update(ctx, id)
        }
    }
}

/**
 * Redraws every widget right after the app is updated.
 *
 * A widget on the home screen is stored by the launcher as a layout that points at resources in
 * the app by number. Installing a new version can renumber those resources, and until the widget
 * is redrawn the launcher can't inflate what it has stored, so it shows "Can't load widget".
 * Android tells the app it was replaced, and this redraws the widgets straight away.
 */
class AppUpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { runCatching { WidgetUpdater.updateAll(context.applicationContext) } } finally { pending?.finish() }
        }
    }
}

/** Bumped on every update so Glance knows the widget needs redrawing (see WidgetUpdater). */
internal val RevisionKey = longPreferencesKey("aquilo_revision")

/** The ↻ time on a widget: refreshes the weather now. */
class RefreshCallback : ActionCallback {
    /**
     * Downloads right away, even if the forecast is fresh. The widgets show "Updating…" while it
     * runs, then redraw with the new weather. Without a connection they go back to the last time
     * after the download gives up.
     */
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val ctx = context.applicationContext
        WidgetUpdater.updatingUntil = Clock.nowMs() + 30_000
        WidgetUpdater.updateAll(ctx)
        try {
            // Any failure (offline, a bad response) just leaves the old forecast showing.
            runCatching {
                withTimeoutOrNull(25_000) { refreshEverything(ctx, force = true) }
            }.onFailure { Log.w("AquiloWidget", "Widget refresh failed", it) }
        } finally {
            WidgetUpdater.updatingUntil = 0
            runCatching { WidgetUpdater.updateAll(ctx) }
        }
    }
}

/**
 * Receiver base for every Aquilo widget. The system calls [onUpdate] every 30 minutes
 * (`updatePeriodMillis` in res/xml/widget_*.xml) while the phone is awake. Each time, the widgets
 * redraw from the stored forecast, which moves them on to the current hour, and a download is
 * queued if the forecast is older than the refresh interval.
 */
abstract class AquiloWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // The rest runs as a background job. Don't call goAsync() here: Glance's onUpdate has
        // already taken the broadcast's one async result, so a second call gets null and crashes.
        Scheduler.widgetTick(context.applicationContext)
    }
}

// ----------------------------------------------------------------------------- per-widget settings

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

// ----------------------------------------------------------------------------- shared rendering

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
    val accent: ColorProvider,
)

/**
 * The widget's background picture, drawn at the widget's real aspect ratio.
 *
 * On Android 12+ it's a plain rectangle: [BaseWidget.Frame] marks it as the widget background, so
 * the launcher clips it with its own corner radius (the same curve it uses for its outline and for
 * other apps' widgets). Older systems don't clip widgets, so there the corners are baked in.
 */
internal fun backgroundBitmap(b: WeatherBundle, cfg: WidgetConfig, size: DpSize): Bitmap? {
    if (cfg.bg == WidgetBg.NONE) return null
    val scale = 1.5f
    val w = (size.width.value * scale).toInt().coerceIn(60, 900)
    val h = (size.height.value * scale).toInt().coerceIn(40, 900)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.alpha = (cfg.opacity.coerceIn(0, 100) * 255 / 100)
    when (cfg.bg) {
        WidgetBg.WEATHER -> {
            val cols = b.palette().gradient.map { it.toArgb() }.toIntArray()
            p.shader = LinearGradient(0f, 0f, w * 0.35f, h.toFloat(), cols, null, Shader.TileMode.CLAMP)
        }
        WidgetBg.LIGHT -> p.color = 0xFFFCFCFC.toInt().also { p.alpha = cfg.opacity * 255 / 100 }
        WidgetBg.DARK -> p.color = 0xFF1C1C1E.toInt().also { p.alpha = cfg.opacity * 255 / 100 }
        WidgetBg.NONE -> {}
    }
    val r = if (Build.VERSION.SDK_INT >= 31) 0f else 24f * scale
    Canvas(bmp).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, p)
    return bmp
}

/** Reads a widget's settings and cached weather. Null when there's no place or no forecast yet. */
private fun load(ctx: Context, appWidgetId: Int, size: DpSize): WidgetData? {
    val cfg = WidgetPrefs.get(ctx, appWidgetId)
    val place = cfg.placeId?.let { id -> allPlaces().firstOrNull { it.id == id } } ?: primaryPlace() ?: return null
    // The stored forecast with "now" moved on to the current hour (see WeatherBundle.currentNow).
    val b = AquiloApp.repo.cached(place)?.let { it.copy(current = it.currentNow()) } ?: return null
    val light = cfg.bg == WidgetBg.LIGHT && cfg.opacity >= 40
    return WidgetData(
        b = b,
        f = Fmt(AquiloApp.settings.value),
        is24h = DateFormat.is24HourFormat(ctx),
        bg = backgroundBitmap(b, cfg, size),
        text = if (light) DarkText else WhiteText,
        dim = ColorProvider(if (light) Color(0xFF6B6B6B) else Color.White.copy(alpha = 0.78f)),
        accent = ColorProvider(if (light) Color(0xFF1E6FE0) else Color(0xFF9FD3FF)),
    )
}

/** A weather icon as a widget image. */
private fun icon(kind: IconKind, px: Int = 144) = ImageProvider(WeatherIconPainter.bitmap(kind, px))

/** Text style for widgets, in the widget's text colours. */
private fun WidgetData.st(size: Int, weight: FontWeight = FontWeight.Normal, dim: Boolean = false, align: TextAlign = TextAlign.Start) =
    TextStyle(color = if (dim) this.dim else text, fontSize = size.sp, fontWeight = weight, textAlign = align)

private val pinCache = HashMap<Int, Bitmap>()

/** Small location pin, drawn so it matches the text colour. */
private fun pin(color: Int): Bitmap = synchronized(pinCache) {
    pinCache.getOrPut(color) {
        val s = 48
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val path = Path().apply {
            addCircle(24f, 18f, 13f, Path.Direction.CW)
            moveTo(13.5f, 25f); lineTo(24f, 44f); lineTo(34.5f, 25f); close()
        }
        c.drawPath(path, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        c.drawCircle(24f, 18f, 5f, p)
        bmp
    }
}

/** Location name, with a pin for the current location. */
@Composable
private fun PlaceLabel(d: WidgetData, size: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (d.b.place.isCurrent) {
            Image(ImageProvider(pin(if (d.text == WhiteText) android.graphics.Color.WHITE else 0xFF111111.toInt())), "Current location",
                GlanceModifier.size((size * 0.95).dp).padding(end = 3.dp))
        }
        Text(d.b.place.name, style = d.st(size, FontWeight.Medium), maxLines = 1)
    }
}

/**
 * Shared setup for every Aquilo widget: exact sizing, loading the data, the background and the
 * tap-to-open action. Subclasses only draw [Body].
 */
abstract class BaseWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    // If drawing a widget ever fails, say why in the log (adb logcat -s AquiloWidget) before Glance
    // shows its error layout, so a broken widget can be diagnosed instead of guessed at.
    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        Log.e("AquiloWidget", "Widget $appWidgetId (${javaClass.simpleName}) failed to draw", throwable)
        super.onCompositionError(context, glanceId, appWidgetId, throwable)
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(0)
        provideContent {
            // Reading the revision ties this content to it: when WidgetUpdater bumps it, the
            // widget is recomposed and load() re-reads settings and weather.
            @Suppress("UNUSED_VARIABLE") val revision = currentState(RevisionKey)
            val size = LocalSize.current
            Frame(load(context, appWidgetId, size))
        }
    }

    /**
     * The widget's outer box: background, rounded corners and tap to open the app, or a prompt to
     * open Aquilo when there's nothing to show yet.
     */
    @Composable
    private fun Frame(d: WidgetData?) {
        // Opens the app on this widget's own place. The address is unique per place so Android
        // keeps a separate tap action for each widget instead of reusing the first one.
        val ctx = LocalContext.current
        val open = if (d == null) actionStartActivity<MainActivity>() else androidx.glance.appwidget.action.actionStartActivity(
            Intent(ctx, MainActivity::class.java)
                .setData(Uri.parse("aquilo://place/" + Uri.encode(d.b.place.id)))
                .putExtra(MainActivity.EXTRA_PLACE, d.b.place.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        // appWidgetBackground() tags the root as the widget's background. Launchers read that tag to
        // round the widget with their own radius, so the corners match the launcher's outline.
        // cornerRadius() covers launchers that don't, using the system's widget radius.
        val round = if (Build.VERSION.SDK_INT >= 31)
            GlanceModifier.appWidgetBackground().cornerRadius(android.R.dimen.system_app_widget_background_radius)
        else GlanceModifier
        if (d == null) {
            Box(
                GlanceModifier.fillMaxSize().then(round).background(ColorProvider(Color(0xFF2A62B5))).clickable(open).padding(16.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Open Aquilo to add a location", style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp, textAlign = TextAlign.Center)) }
            return
        }
        val base = GlanceModifier.fillMaxSize().then(round).clickable(open)
        Box(if (d.bg != null) base.background(ImageProvider(d.bg), ContentScale.FillBounds) else base) { Body(d) }
    }

    /** The widget's own layout, drawn inside [Frame]. */
    @Composable
    internal abstract fun Body(d: WidgetData)
}

/** When the weather was last updated; tap to refresh. */
@Composable
private fun UpdatedTime(d: WidgetData, short: Boolean = false) {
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
private fun Header(d: WidgetData, big: Int) {
    val b = d.b
    val c = b.current
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            PlaceLabel(d, 15)
            Text(Conditions.describe(c.code, !b.isNightNow), style = d.st(13, dim = true), maxLines = 1)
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
private fun HourlyRow(d: WidgetData, count: Int) {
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
private fun DailyColumns(d: WidgetData, count: Int) {
    val b = d.b
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        b.forecastDays.take(count).forEach { day ->
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                val label = if (day.date == b.today) "Today" else day.date.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.getDefault())
                Text(label, style = d.st(12, dim = true, align = TextAlign.Center), maxLines = 1)
                Image(icon(Conditions.icon(day.code, true), 96), null, GlanceModifier.size(28.dp).padding(vertical = 2.dp))
                Text(d.f.temp(day.tMax), style = d.st(14, FontWeight.Medium, align = TextAlign.Center))
                Text(d.f.temp(day.tMin), style = d.st(12, dim = true, align = TextAlign.Center))
            }
        }
    }
}

// ----------------------------------------------------------------------------- the widgets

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
            if (!small) Text(Conditions.describe(c.code, !b.isNightNow), style = d.st(12, dim = true), maxLines = 1)
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                b.todayDaily?.let { Text("${d.f.temp(it.tMax)} / ${d.f.temp(it.tMin)}", style = d.st(12, dim = true), maxLines = 1) }
                Spacer(GlanceModifier.defaultWeight())
                // When it was last updated; tap to refresh. Just the symbol on a narrow widget.
                UpdatedTime(d, short = LocalSize.current.width < 150.dp)
            }
        }
    }
}

/** Small filled arrow for the current location, matching the text colour. */
private val arrowCache = HashMap<Int, Bitmap>()
/** The arrow bitmap for a text colour, cached. */
private fun arrow(color: Int): Bitmap = synchronized(arrowCache) {
    arrowCache.getOrPut(color) {
        val s = 40
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val path = Path().apply { moveTo(36f, 4f); lineTo(4f, 18f); lineTo(19f, 21f); lineTo(22f, 36f); close() }
        Canvas(bmp).drawPath(path, p)
        bmp
    }
}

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
                if (b.place.isCurrent) Image(ImageProvider(arrow(if (d.text == WhiteText) android.graphics.Color.WHITE else 0xFF111111.toInt())),
                    "Current location", GlanceModifier.size(11.dp).padding(start = 3.dp))
            }
            Text(d.f.temp(c.temp), style = d.st(if (small) 34 else 44))
            Spacer(GlanceModifier.defaultWeight())
            if (!small) Image(icon(Conditions.icon(c.code, !b.isNightNow), 96), null, GlanceModifier.size(20.dp).padding(bottom = 2.dp))
            Text(Conditions.describe(c.code, !b.isNightNow), style = d.st(13, FontWeight.Medium), maxLines = 1)
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                b.todayDaily?.let { Text("H:${d.f.temp(it.tMax)} L:${d.f.temp(it.tMin)}", style = d.st(13, FontWeight.Medium), maxLines = 1) }
                Spacer(GlanceModifier.defaultWeight())
                UpdatedTime(d, short = LocalSize.current.width < 150.dp)
            }
        }
    }
}

/** 4×1: a single slim line. */
class StripWidget : BaseWidget() {
    @Composable
    override fun Body(d: WidgetData) {
        val b = d.b
        val c = b.current
        Row(GlanceModifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(icon(Conditions.icon(c.code, !b.isNightNow)), null, GlanceModifier.size(40.dp))
            Text(d.f.temp(c.temp), style = d.st(30), modifier = GlanceModifier.padding(start = 6.dp, end = 12.dp))
            Column(GlanceModifier.defaultWeight()) {
                PlaceLabel(d, 14)
                Text(Conditions.describe(c.code, !b.isNightNow) + (b.todayDaily?.let { "  ${d.f.temp(it.tMax)} / ${d.f.temp(it.tMin)}" } ?: ""),
                    style = d.st(12, dim = true), maxLines = 1)
            }
            if (LocalSize.current.width > 260.dp) UpdatedTime(d)
        }
    }
}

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

/** One day in the daily list widget: weekday, precipitation chance, day and night icons, high and low. */
@Composable
private fun ColumnScope.DayRow(d: WidgetData, day: DailyPoint) {
    Row(GlanceModifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(dayLabel(d.b, day.date), style = d.st(14), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
        Text(if (day.precipProbMax >= 10) "${day.precipProbMax}%" else "", style = TextStyle(color = d.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End),
            modifier = GlanceModifier.width(40.dp))
        Image(icon(Conditions.icon(day.code, true), 96), null, GlanceModifier.size(26.dp).padding(horizontal = 2.dp))
        Image(icon(Conditions.icon(day.nightCode, false), 96), null, GlanceModifier.size(26.dp).padding(horizontal = 2.dp))
        Text(d.f.temp(day.tMax), style = d.st(14, FontWeight.Medium, align = TextAlign.End), modifier = GlanceModifier.width(40.dp))
        Text(d.f.temp(day.tMin), style = d.st(14, dim = true, align = TextAlign.End), modifier = GlanceModifier.width(40.dp))
    }
}

/** Registers the 1×1 widget with Android. */
class MiniWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = MiniWidget() }
/** Registers the compact widget with Android. */
class CompactWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = CompactWidget() }
/** Registers the hourly strip widget with Android. */
class StripWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = StripWidget() }
/** Registers the wide widget with Android. */
class WideWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WideWidget() }
/** Registers the daily list widget with Android. */
class DailyWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DailyWidget() }
/** Registers the forecast widget with Android. */
class ForecastWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = ForecastWidget() }
/** Registers the 2×2 summary widget with Android. */
class SummaryWidgetReceiver : AquiloWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = SummaryWidget() }
