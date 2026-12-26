/*
 * Redrawing the widgets: after a refresh, every half hour, after an app update and when ↻ is tapped.
 *
 * Android and the launcher know these classes by name, so don't rename or move them.
 */
package io.github.lionblaze55.aquilo.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.attempt
import io.github.lionblaze55.aquilo.settings.action
import io.github.lionblaze55.aquilo.work.Scheduler
import io.github.lionblaze55.aquilo.work.refreshEverything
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
        AllWidgets.forEach { attempt("redraw a widget") { refresh(ctx, it) } }
    }

    /** Redraws every placed instance of one widget type, bumping its revision so Glance recomposes. */
    private suspend fun refresh(ctx: Context, widget: GlanceAppWidget) {
        GlanceAppWidgetManager(ctx).getGlanceIds(widget.javaClass).forEach { id ->
            updateAppWidgetState(ctx, id) { it[RevisionKey] = Clock.nowMs() }
            widget.update(ctx, id)
        }
    }
}

/** Bumped on every update so Glance knows the widget needs redrawing (see WidgetUpdater). */
internal val RevisionKey = longPreferencesKey("aquilo_revision")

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
            try { attempt("redraw the widgets") { WidgetUpdater.updateAll(context.applicationContext) } } finally { pending?.finish() }
        }
    }
}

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
            attempt("redraw the widgets") { WidgetUpdater.updateAll(ctx) }
        }
    }
}
