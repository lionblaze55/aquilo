/*
 * When background work runs: the regular weather refresh, the morning notification and the widgets'
 * half-hourly redraw. What it does is in Workers.kt.
 */
package io.github.lionblaze55.aquilo.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import io.github.lionblaze55.aquilo.AquiloApp
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.primaryPlace
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Schedules the background work: the periodic refresh and the morning notification. */
object Scheduler {
    private const val REFRESH = "aquilo-refresh"
    private const val DAILY = "aquilo-daily"

    /**
     * Schedules background work to match the current settings. Runs every time the app's process
     * starts, so it must leave a waiting daily notification alone; [dailyChanged] moves it when
     * its settings have changed.
     */
    fun apply(ctx: Context, dailyChanged: Boolean = false) {
        val s = AquiloApp.settings.value
        val wm = WorkManager.getInstance(ctx)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        if (s.refreshHours > 0) {
            wm.enqueueUniquePeriodicWork(
                REFRESH, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<RefreshWorker>(s.refreshHours.toLong(), TimeUnit.HOURS).setConstraints(net).build(),
            )
        } else wm.cancelUniqueWork(REFRESH)

        if (s.dailyNotification) scheduleDaily(ctx, s.dailyNotificationHour, move = dailyChanged)
        else wm.cancelUniqueWork(DAILY)
    }

    /**
     * Schedules the daily notification for the next [hour] o'clock. With [move] false, one that's
     * already waiting is kept, even if it's running late: Android often starts the app just to run
     * it, and rescheduling at that moment would push it to tomorrow every time. With [move] true
     * its next run is changed (new settings, or [DailyWorker] booking tomorrow's).
     */
    internal fun scheduleDaily(ctx: Context, hour: Int, move: Boolean) {
        val at = nextDaily(LocalDateTime.ofInstant(Clock.instant(), ZoneId.systemDefault()),
            hour).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            DAILY, if (move) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DailyWorker>(24, TimeUnit.HOURS).setNextScheduleTimeOverride(at).build(),
        )
    }

    /** The next time it's [hour] o'clock after [now]. */
    internal fun nextDaily(now: LocalDateTime, hour: Int): LocalDateTime {
        val today = now.toLocalDate().atTime(hour, 0)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /**
     * Queues a background download if the first place's forecast is older than the refresh
     * interval. Widgets call this each time they redraw, which gives the phone another chance to
     * run a download it has been holding back.
     */
    fun refreshIfStale(ctx: Context) {
        val hours = AquiloApp.settings.value.refreshHours
        if (hours <= 0) return
        val b = primaryPlace()?.let { AquiloApp.repo.cached(it) }
        if (b == null || Clock.nowMs() - b.fetchedAt > hours * 3_600_000L - 5 * 60_000L) refreshNow(ctx, ExistingWorkPolicy.KEEP)
    }

    /** Queues a [WidgetTickWorker]. Repeated calls while one is waiting are ignored. */
    fun widgetTick(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "aquilo-widget-tick", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<WidgetTickWorker>().build(),
        )
    }

    /** Refreshes every place once, now, in the background. */
    fun refreshNow(ctx: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "aquilo-refresh-now", policy,
            OneTimeWorkRequestBuilder<RefreshWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build(),
        )
    }
}
