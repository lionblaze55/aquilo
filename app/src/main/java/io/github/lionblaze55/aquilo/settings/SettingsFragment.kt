/*
 * The settings screen. To add a setting, see the steps at the top of data/Settings.kt.
 */
@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package io.github.lionblaze55.aquilo.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.preference.PreferenceCategory
import android.preference.PreferenceFragment
import android.preference.SwitchPreference
import android.text.format.DateFormat
import android.widget.Toast
import io.github.lionblaze55.aquilo.MainActivity
import io.github.lionblaze55.aquilo.SettingsActivity
import io.github.lionblaze55.aquilo.data.AppUpdater
import io.github.lionblaze55.aquilo.data.AqiScale
import io.github.lionblaze55.aquilo.data.Backup
import io.github.lionblaze55.aquilo.data.LocationHelper
import io.github.lionblaze55.aquilo.data.PressureUnit
import io.github.lionblaze55.aquilo.data.SettingsStore
import io.github.lionblaze55.aquilo.data.UpdateSession
import io.github.lionblaze55.aquilo.data.WEATHER_MODELS
import io.github.lionblaze55.aquilo.data.WindUnit
import io.github.lionblaze55.aquilo.work.Gadgetbridge
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val REQ_LOCATION = 51
private const val REQ_NOTIF = 52
private const val REQ_EXPORT = 61
private const val REQ_IMPORT = 62

/** All settings, built in code as one preference screen with groups. */
class SettingsFragment : PreferenceFragment() {
    private var pendingSwitch: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferenceManager.sharedPreferencesName = SettingsStore.FILE
        val screen = preferenceManager.createPreferenceScreen(activity)
        preferenceScreen = screen
        screen.category("Units") { units() }
        screen.category("Location") { location() }
        screen.category("Weather updates") { weatherUpdates() }
        screen.category("Notifications") { notifications() }
        screen.category("Connected devices") { connectedDevices() }
        screen.category("Display") { display() }
        screen.category("Backup") { backup() }
        screen.category("App updates") { appUpdates() }
        screen.category("About") { about() }
        when (activity.intent.getStringExtra(SettingsActivity.EXTRA_ACTION)) {
            SettingsActivity.ACTION_EXPORT -> export()
            SettingsActivity.ACTION_IMPORT -> import()
        }
    }

    // ---- the settings, group by group ----
    // The keys must be the ones in ALL_SETTINGS (data/Settings.kt).

    /** Units of measurement. */
    private fun PreferenceCategory.units() {
        list("temp", "Temperature", listOf("C" to "Celsius (°C)", "F" to "Fahrenheit (°F)"))
        list("wind", "Wind speed", WindUnit.values().map { it.name to it.label })
        list("pressure", "Pressure", PressureUnit.values().map { it.name to it.label })
        list("precip", "Precipitation", listOf("MM" to "Millimetres (mm)", "IN" to "Inches (in)"))
        list("dist", "Visibility distance", listOf("KM" to "Kilometres (km)", "MI" to "Miles (mi)"))
        list("aqi", "Air quality index", AqiScale.values().map { it.name to it.label })
    }

    /** Where to show the weather for. */
    private fun PreferenceCategory.location() {
        switch("useCurrent", "Use current location", "Show the weather where you are as your first location").guard(REQ_LOCATION)
    }

    /** How often to refresh, and from which forecast model. */
    private fun PreferenceCategory.weatherUpdates() {
        list("refreshHours", "Auto refresh", listOf("0" to "Never", "1" to "Every hour", "3" to "Every 3 hours", "6" to "Every 6 hours",
            "12" to "Every 12 hours"))
        list("model", "Forecast model", WEATHER_MODELS.entries.map { it.key to it.value })
    }

    /** What to notify about. These ask for permission first. */
    private fun PreferenceCategory.notifications() {
        switch("statusBarTemp", "Temperature in status bar", "Keep the current temperature in the status bar").guard(REQ_NOTIF)
        switch("dailyNotif", "Daily forecast", "Get today's forecast every morning").guard(REQ_NOTIF)
        val is24h = DateFormat.is24HourFormat(activity)
        val fmt = DateTimeFormatter.ofPattern(if (is24h) "HH:mm" else "h:mm a")
        list("dailyNotifHour", "Daily forecast time", (5..22).map { it.toString() to LocalTime.of(it, 0).format(fmt) }).dependency = "dailyNotif"
        switch("alertNotif", "Severe weather alerts", "Official warnings from the US National Weather Service").guard(REQ_NOTIF)
    }

    /** Sending the weather to a watch or band. */
    private fun PreferenceCategory.connectedDevices() {
        val found = Gadgetbridge.installed(activity)
        switch("gadgetbridge", "Send weather to Gadgetbridge",
            if (found.isEmpty()) "Gadgetbridge isn't installed. Weather will be sent once it is."
            else "Shares forecasts with your watch or band after every update")
        action("Send to Gadgetbridge now", if (found.isEmpty()) "No Gadgetbridge app found" else found.joinToString { it.substringAfterLast('.') }) {
            val n = Gadgetbridge.send(activity, force = true)
            toast(if (n > 0) "Weather sent to Gadgetbridge" else "Gadgetbridge isn't installed, or no weather has loaded yet")
        }
    }

    /** How the app looks. */
    private fun PreferenceCategory.display() {
        list("animations", "Animations", listOf(
            "FULL" to "Full: animated sky, rain, snow and motion",
            "REDUCED" to "Reduced: still sky and simple fades",
            "OFF" to "Off: no motion",
        )).summary = "%s"
        switch("showAlerts", "Show weather alerts", null)
        switch("moonMode", "Moon mode", "Open each location on the Moon: an animated phase, its cycle and details, then the weather")
        switch("moonLover", "Moon lover",
            "Adds this moon's traditional name, what the phase is good for with a small ritual, the moon's sign, the next festival on the " +
                "Wheel of the Year, and correspondences. Shown in Moon mode, and when you tap the Moon card")
    }

    /** Saving settings to a file and back. */
    private fun PreferenceCategory.backup() {
        action("Export settings", "Save your settings and locations to a file") { export() }
        action("Import settings", "Restore settings and locations from a file") { import() }
    }

    /** New versions of Aquilo. */
    private fun PreferenceCategory.appUpdates() {
        switch("checkUpdates", "Check for updates when the app opens",
            "Shows a popup when a new version of Aquilo is out. Turn this back on if you chose \"Don't show again\"")
        action("Check for updates now", "You have version ${AppUpdater.installedVersion(activity)}") { checkForUpdate() }
    }

    /** The way to the About page. */
    private fun PreferenceCategory.about() {
        action("About Aquilo", "Version ${AppUpdater.installedVersion(activity)}") {
            startActivity(Intent(activity, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_ABOUT, true))
        }
    }

    // ---- app updates ----

    /** Runs the update check while Settings is open. */
    private val scope = MainScope()

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    /** Asks GitHub for a new version. If there is one, the app opens with the update popup. */
    private fun checkForUpdate() {
        val ctx = activity
        toast("Checking for updates…")
        scope.launch {
            val result = runCatching { AppUpdater.latest(ctx) }
            if (activity == null) return@launch
            result.onFailure { toast("Couldn't reach GitHub. Check your connection and try again."); return@launch }
            AppUpdater.markChecked(ctx)
            val installed = AppUpdater.installedVersion(ctx)
            val release = result.getOrNull()
            if (release == null || !AppUpdater.isNewer(release.version, installed)) {
                toast("You're on the latest version ($installed)")
                return@launch
            }
            UpdateSession.offer(release)
            startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    /** Shows a short message at the bottom of the screen. */
    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()

    // ---- permissions ----

    /** Makes a switch ask for the permission it needs before it can be turned on. */
    private fun SwitchPreference.guard(request: Int) {
        setOnPreferenceChangeListener { switch, turnedOn ->
            val missing = if (turnedOn == true) missingPermissions(request) else emptyArray()
            if (missing.isEmpty()) return@setOnPreferenceChangeListener true
            pendingSwitch = switch.key
            requestPermissions(missing, request)
            false
        }
    }

    /** The permissions a switch needs that the user hasn't given yet. */
    private fun missingPermissions(request: Int): Array<String> = when {
        request == REQ_LOCATION ->
            if (LocationHelper.hasPermission(activity)) emptyArray()
            else arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        // Notifications have only needed permission since Android 13.
        Build.VERSION.SDK_INT < 33 || activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED ->
            emptyArray()
        else -> arrayOf(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        val key = pendingSwitch ?: return
        pendingSwitch = null
        if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
            (findPreference(key) as? SwitchPreference)?.isChecked = true
        } else toast("Permission is needed for this option")
    }

    // ---- backup ----

    /** Lets the user choose where to save a backup file. */
    private fun export() {
        startActivityForResult(
            Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE, "aquilo-settings.json"),
            REQ_EXPORT,
        )
    }

    /** Lets the user pick a backup file to import. */
    private fun import() {
        startActivityForResult(
            Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream")),
            REQ_IMPORT,
        )
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri: Uri = data?.data ?: return
        if (resultCode != Activity.RESULT_OK) return
        when (requestCode) {
            REQ_EXPORT -> Backup.export(activity, uri)
                .onSuccess { toast("Settings and $it locations exported") }
                .onFailure { toast("Couldn't export: ${it.message}") }
            REQ_IMPORT -> Backup.import(activity, uri)
                .onSuccess { toast("Settings restored" + if (it > 0) " with $it locations" else ""); activity.recreate() }
                .onFailure { toast("Couldn't import: ${it.message}") }
        }
    }
}
