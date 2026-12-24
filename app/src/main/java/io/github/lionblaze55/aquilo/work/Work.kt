/*
 * Background work (WorkManager): periodic refresh, the daily forecast notification, the
 * status-bar temperature and severe-alert notifications.
 */
package io.github.lionblaze55.aquilo.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import androidx.work.WorkerParameters
import io.github.lionblaze55.aquilo.AquiloApp
import io.github.lionblaze55.aquilo.MainActivity
import io.github.lionblaze55.aquilo.R
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.LocationHelper
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.WeatherIconPainter
import io.github.lionblaze55.aquilo.widget.WidgetUpdater
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** The location shown in widgets and notifications: the first one in the user's list. */
fun primaryPlace(): Place? {
    val s = AquiloApp.settings.value
    val cur = AquiloApp.places.current.value
    return if (s.useCurrentLocation && cur != null) cur else AquiloApp.places.saved.value.firstOrNull()
}

/** Every place the app shows: the current location (if it's on) followed by the saved places. */
fun allPlaces(): List<Place> {
    val s = AquiloApp.settings.value
    val cur = AquiloApp.places.current.value
    return (if (s.useCurrentLocation && cur != null) listOf(cur) else emptyList()) + AquiloApp.places.saved.value
}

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
        val at = nextDaily(LocalDateTime.now(), hour).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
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
        if (b == null || System.currentTimeMillis() - b.fetchedAt > hours * 3_600_000L - 5 * 60_000L) refreshNow(ctx, ExistingWorkPolicy.KEEP)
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
            if (prev == null || kotlin.math.abs(prev.lat - loc.latitude) > 0.05 || kotlin.math.abs(prev.lon - loc.longitude) > 0.05) {
                AquiloApp.places.setCurrent(LocationHelper.reverse(ctx, loc.latitude, loc.longitude))
            }
        }
    }
    val ok = kotlinx.coroutines.coroutineScope {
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
        runCatching { WidgetUpdater.updateAll(ctx) }
        runCatching { Notifier.updateAll(ctx) }
        runCatching { Scheduler.refreshIfStale(ctx) }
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

/**
 * All of Aquilo's notifications: the ongoing temperature in the status bar, the daily forecast
 * and weather alerts.
 */
object Notifier {
    private const val CH_CURRENT = "current"
    private const val CH_DAILY = "daily"
    private const val CH_ALERTS = "alerts"
    private const val ID_CURRENT = 1
    private const val ID_DAILY = 2

    /** Creates the notification channels (needed once, on Android 8 and later). */
    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(listOf(
            NotificationChannel(CH_CURRENT, "Current temperature", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows the temperature in the status bar"; setShowBadge(false)
            },
            NotificationChannel(CH_DAILY, "Daily forecast", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CH_ALERTS, "Severe weather alerts", NotificationManager.IMPORTANCE_HIGH),
        ))
    }

    /** Whether notifications may be posted: permission granted (Android 13+) and not blocked. */
    private fun allowed(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    /** A tap action that opens the app on [placeId]. */
    private fun openIntent(ctx: Context, placeId: String?, req: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        placeId?.let { i.putExtra(MainActivity.EXTRA_PLACE, it) }
        return PendingIntent.getActivity(ctx, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Updates the status bar notification and posts any new weather alerts. */
    fun updateAll(ctx: Context) {
        statusBar(ctx)
        alerts(ctx)
    }

    /** A small icon showing the temperature as text, for the status bar. */
    private fun tempIcon(text: String): IconCompat {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER
            textSize = 80f
        }
        while (p.measureText(text) > size * 0.98f && p.textSize > 20) p.textSize -= 2
        val fm = p.fontMetrics
        Canvas(bmp).drawText(text, size / 2f, size / 2f - (fm.ascent + fm.descent) / 2, p)
        return IconCompat.createWithBitmap(bmp)
    }

    /** Shows or removes the ongoing current-temperature notification, as set in settings. */
    private fun statusBar(ctx: Context) {
        val nm = NotificationManagerCompat.from(ctx)
        val s = AquiloApp.settings.value
        val p = primaryPlace()
        val b = p?.let { AquiloApp.repo.cached(it) }
        if (!s.statusBarTemp || b == null || !allowed(ctx)) { nm.cancel(ID_CURRENT); return }
        val f = Fmt(s)
        val c = b.currentNow()
        val d = b.todayDaily
        val n = NotificationCompat.Builder(ctx, CH_CURRENT)
            .setSmallIcon(tempIcon(f.temp(c.temp)))
            .setLargeIcon(WeatherIconPainter.bitmap(Conditions.icon(c.code, !b.isNightNow), 128))
            .setContentTitle("${f.temp(c.temp)} · ${Conditions.describe(c.code, !b.isNightNow)}")
            .setContentText(buildString {
                append(b.place.name)
                if (d != null) append(" · ${f.temp(d.tMax)} / ${f.temp(d.tMin)}")
                append(" · Feels like ${f.temp(c.feelsLike)}")
            })
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openIntent(ctx, b.place.id, 1))
            .build()
        runCatching { nm.notify(ID_CURRENT, n) }
    }

    /** Posts today's forecast for a place. */
    fun daily(ctx: Context, b: WeatherBundle) {
        if (!allowed(ctx)) return
        val f = Fmt(AquiloApp.settings.value)
        val d = b.todayDaily ?: return
        val n = NotificationCompat.Builder(ctx, CH_DAILY)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setLargeIcon(WeatherIconPainter.bitmap(Conditions.icon(d.code, true), 128))
            .setContentTitle("Today in ${b.place.name}: ${f.temp(d.tMax)} / ${f.temp(d.tMin)}")
            .setContentText(Summary.dailyLine(b, f))
            .setStyle(NotificationCompat.BigTextStyle().bigText(Summary.dailyLine(b, f) + "\n" + Summary.headline(b, f, android.text.format.DateFormat.is24HourFormat(ctx))))
            .setAutoCancel(true)
            .setContentIntent(openIntent(ctx, b.place.id, 2))
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(ID_DAILY, n) }
    }

    /** Posts a notification for each new weather alert, once per alert. */
    private fun alerts(ctx: Context) {
        val s = AquiloApp.settings.value
        if (!s.alertNotifications || !allowed(ctx)) return
        val prefs = ctx.getSharedPreferences("notified_alerts", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("ids", emptySet())!!.toMutableSet()
        allPlaces().forEach { p ->
            val b = AquiloApp.repo.cached(p) ?: return@forEach
            b.alerts.filter { it.id !in seen && io.github.lionblaze55.aquilo.data.Api.severityRank(it.severity) >= 2 }.forEach { a ->
                val n = NotificationCompat.Builder(ctx, CH_ALERTS)
                    .setSmallIcon(R.drawable.ic_stat_weather)
                    .setContentTitle("${a.event} · ${b.place.name}")
                    .setContentText(a.headline.ifBlank { a.description.take(120) })
                    .setStyle(NotificationCompat.BigTextStyle().bigText(a.headline + "\n\n" + a.description.take(600)))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_EVENT)
                    .setAutoCancel(true)
                    .setContentIntent(openIntent(ctx, b.place.id, 3 + (a.id.hashCode() and 0xFFFF)))
                    .build()
                runCatching { NotificationManagerCompat.from(ctx).notify(a.id.hashCode(), n) }
                seen += a.id
            }
        }
        prefs.edit().putStringSet("ids", seen.toList().takeLast(200).toSet()).apply()
    }
}
