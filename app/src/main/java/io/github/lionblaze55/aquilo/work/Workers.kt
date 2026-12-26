/*
 * The background jobs. Android starts these by class name, and remembers them across app updates,
 * so never rename or move a worker class.
 */
package io.github.lionblaze55.aquilo.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.lionblaze55.aquilo.AquiloApp
import io.github.lionblaze55.aquilo.data.LocationHelper
import io.github.lionblaze55.aquilo.data.allPlaces
import io.github.lionblaze55.aquilo.data.attempt
import io.github.lionblaze55.aquilo.data.primaryPlace
import io.github.lionblaze55.aquilo.widget.WidgetUpdater
import kotlin.math.abs
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Fetches every place, then updates the notification, widgets and Gadgetbridge. [force] downloads
 * even if the forecast is fresh (the widget's refresh button). Returns false if any place failed.
 */
suspend fun refreshEverything(ctx: Context, force: Boolean): Boolean {
    val s = AquiloApp.settings.value
    // Best-effort location update (no background-location permission needed for last known fix).
    if (s.useCurrentLocation) {
        LocationHelper.lastKnown(ctx)?.let { loc ->
            val prev = AquiloApp.places.current.value
            if (prev == null || abs(prev.lat - loc.latitude) > 0.05 || abs(prev.lon - loc.longitude) > 0.05) {
                AquiloApp.places.setCurrent(LocationHelper.reverse(ctx, loc.latitude, loc.longitude))
            }
        }
    }
    val ok = coroutineScope {
        allPlaces().map { p -> async { AquiloApp.repo.refresh(p, force).isSuccess } }.awaitAll().all { it }
    }
    Notifier.updateAll(ctx)
    WidgetUpdater.updateAll(ctx)
    Gadgetbridge.send(ctx)
    return ok
}

/** Background refresh, run on a schedule or when a widget finds its forecast old. */
class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ok = refreshEverything(applicationContext, force = false)
        return if (ok || runAttemptCount > 2) Result.success() else Result.retry()
    }
}

/**
 * Runs each time the widgets' 30-minute timer fires: redraws the widgets and the status-bar
 * notification from the stored forecast (moving them on to the current hour), then queues a
 * download if the forecast is getting old.
 */
class WidgetTickWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        attempt("redraw the widgets") { WidgetUpdater.updateAll(ctx) }
        attempt("update the notifications") { Notifier.updateAll(ctx) }
        attempt("plan a refresh") { Scheduler.refreshIfStale(ctx) }
        return Result.success()
    }
}

/** Posts the daily forecast notification at the chosen hour. */
class DailyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        // Book tomorrow's for the exact hour, so a late run today doesn't make every later one late.
        val s = AquiloApp.settings.value
        if (s.dailyNotification) Scheduler.scheduleDaily(applicationContext, s.dailyNotificationHour, move = true)
        val p = primaryPlace() ?: return Result.success()
        val b = AquiloApp.repo.refresh(p, force = false).getOrNull() ?: AquiloApp.repo.cached(p) ?: return Result.success()
        Notifier.daily(applicationContext, b)
        return Result.success()
    }
}
