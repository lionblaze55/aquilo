/*
 * Notifications: the temperature in the status bar, the morning forecast and weather warnings.
 */
package io.github.lionblaze55.aquilo.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.lionblaze55.aquilo.AquiloApp
import io.github.lionblaze55.aquilo.MainActivity
import io.github.lionblaze55.aquilo.R
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.allPlaces
import io.github.lionblaze55.aquilo.data.attempt
import io.github.lionblaze55.aquilo.data.primaryPlace
import io.github.lionblaze55.aquilo.data.services.WeatherAlerts
import io.github.lionblaze55.aquilo.ui.WeatherIconPainter
import io.github.lionblaze55.aquilo.ui.tiles.Today
import io.github.lionblaze55.aquilo.widget.icon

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

    /** Whether we have permission to show notifications. Android has only asked for it since version 13. */
    fun hasPermission(ctx: Context): Boolean = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Whether notifications may be posted: we have permission, and they aren't blocked in the phone's settings. */
    private fun allowed(ctx: Context): Boolean = hasPermission(ctx) && NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    /**
     * Whether any notification is turned on that could show up for these [places]. Warnings are on from
     * the start but only exist in the US.
     */
    fun isWanted(s: AppSettings, places: List<Place>): Boolean =
        s.statusBarTemp || s.dailyNotification || s.alertNotifications && places.any { WeatherAlerts.covers(it) }

    /** Shows a notification, if we're allowed to. */
    @SuppressLint("MissingPermission") // allowed() checks it
    private fun post(ctx: Context, id: Int, n: Notification) {
        if (allowed(ctx)) attempt("show a notification") { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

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
            color = Color.WHITE; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER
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
        post(ctx, ID_CURRENT, n)
    }

    /** Posts today's forecast for a place. */
    fun daily(ctx: Context, b: WeatherBundle) {
        if (!allowed(ctx)) return
        val f = Fmt(AquiloApp.settings.value)
        val d = b.todayDaily ?: return
        val n = NotificationCompat.Builder(ctx, CH_DAILY)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setLargeIcon(WeatherIconPainter.bitmap(Conditions.icon(d.allDayCode, true), 128))
            .setContentTitle("Today in ${b.place.name}: ${f.temp(d.tMax)} / ${f.temp(d.tMin)}")
            .setContentText(Summary.dailyLine(b, f))
            .setStyle(NotificationCompat.BigTextStyle().bigText(Summary.dailyLine(b, f) + "\n" + Summary.headline(b, f,
                DateFormat.is24HourFormat(ctx))))
            .setAutoCancel(true)
            .setContentIntent(openIntent(ctx, b.place.id, 2))
            .build()
        post(ctx, ID_DAILY, n)
    }

    /** Posts a notification for each new weather alert, once per alert. */
    private fun alerts(ctx: Context) {
        val s = AquiloApp.settings.value
        if (!s.alertNotifications || !allowed(ctx)) return
        val prefs = ctx.getSharedPreferences("notified_alerts", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("ids", emptySet())!!.toMutableSet()
        allPlaces().forEach { p ->
            val b = AquiloApp.repo.cached(p) ?: return@forEach
            b.alerts.filter { it.id !in seen && WeatherAlerts.severityRank(it.severity) >= 2 }.forEach { a ->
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
                post(ctx, a.id.hashCode(), n)
                seen += a.id
            }
        }
        prefs.edit().putStringSet("ids", seen.toList().takeLast(200).toSet()).apply()
    }
}
