/*
 * Application entry point. Holds the app-wide singletons (settings, places, repository) and
 * reacts to settings changes: rescheduling background work and refreshing notifications, widgets
 * and Gadgetbridge. Also warms up drawing assets off the main thread at launch.
 */
package io.github.lionblaze55.aquilo

import android.app.Application
import androidx.core.content.pm.PackageInfoCompat
import io.github.lionblaze55.aquilo.data.PlaceStore
import io.github.lionblaze55.aquilo.data.SettingsStore
import io.github.lionblaze55.aquilo.data.WeatherRepository
import io.github.lionblaze55.aquilo.data.attempt
import io.github.lionblaze55.aquilo.ui.sky.MoonRender
import io.github.lionblaze55.aquilo.ui.sky.SkyArt
import io.github.lionblaze55.aquilo.widget.WidgetUpdater
import io.github.lionblaze55.aquilo.work.Gadgetbridge
import io.github.lionblaze55.aquilo.work.Notifier
import io.github.lionblaze55.aquilo.work.Scheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * Application entry point: holds the shared settings, places and repository, warms caches,
 * schedules background work, and keeps notifications, widgets and Gadgetbridge in step with
 * settings.
 */
class AquiloApp : Application() {
    private val scope = MainScope()

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings.saveMissing()
        scope.launch(Dispatchers.Default) { attempt("prepare the sky") { SkyArt.warm(); MoonRender.warm() } }
        Notifier.createChannels(this)
        Scheduler.apply(this)
        // Belt and braces for AppUpdatedReceiver: the first time a new version starts, redraw the
        // widgets so none is left showing "Can't load widget" with a layout from the old version.
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).let { PackageInfoCompat.getLongVersionCode(it) } }.getOrDefault(0L)
        val ui = getSharedPreferences("ui", MODE_PRIVATE)
        if (ui.getLong("widgetsDrawnFor", -1L) != version) {
            ui.edit().putLong("widgetsDrawnFor", version).apply()
            scope.launch(Dispatchers.Default) { attempt("redraw the widgets") { WidgetUpdater.updateAll(this@AquiloApp) } }
        }
        // Settings can change from the native settings screen, the app, or a restored backup.
        settings.onChange { old, new ->
            val dailyChanged = old.dailyNotification != new.dailyNotification || old.dailyNotificationHour != new.dailyNotificationHour
            if (old.refreshHours != new.refreshHours || dailyChanged) Scheduler.apply(this, dailyChanged)
            if (old.model != new.model) Scheduler.refreshNow(this)
            scope.launch(Dispatchers.Default) {
                Notifier.updateAll(this@AquiloApp)
                WidgetUpdater.updateAll(this@AquiloApp)
                Gadgetbridge.send(this@AquiloApp)
            }
        }
    }

    companion object {
        lateinit var instance: AquiloApp
            private set
        val settings by lazy { SettingsStore(instance) }
        val places by lazy { PlaceStore(instance) }
        val repo by lazy { WeatherRepository(instance, settings) }
    }
}
