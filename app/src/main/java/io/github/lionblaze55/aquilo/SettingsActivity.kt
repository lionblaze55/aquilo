/*
 * Settings, built with the platform's own preference screens so they match the phone's own
 * system settings. Also the About page, data sources and open-source licences.
 * To add a setting: add the field to AppSettings (data/Stores.kt), then a row here.
 */
@file:Suppress("DEPRECATION")

package io.github.lionblaze55.aquilo

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.preference.ListPreference
import android.preference.Preference
import android.preference.PreferenceCategory
import android.preference.PreferenceFragment
import android.preference.PreferenceScreen
import android.preference.SwitchPreference
import android.view.MenuItem
import android.widget.Toast
import io.github.lionblaze55.aquilo.data.AqiScale
import io.github.lionblaze55.aquilo.data.Backup
import io.github.lionblaze55.aquilo.data.LocationHelper
import io.github.lionblaze55.aquilo.data.PressureUnit
import io.github.lionblaze55.aquilo.data.SettingsStore
import io.github.lionblaze55.aquilo.data.WEATHER_MODELS
import io.github.lionblaze55.aquilo.data.WindUnit
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Settings built from the platform's own preference framework and device-default theme,
 * so it renders with the phone's own native switches, lists and dialogs and matches the
 * system settings on any device.
 */
class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val about = intent.getBooleanExtra(EXTRA_ABOUT, false)
        title = if (about) "About Aquilo" else "Settings"
        actionBar?.setDisplayHomeAsUpEnabled(true)
        if (savedInstanceState == null) {
            fragmentManager.beginTransaction()
                .replace(android.R.id.content, if (about) AboutFragment() else SettingsFragment())
                .commit()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) { finish(); return true }
        return super.onOptionsItemSelected(item)
    }

    companion object {
        const val EXTRA_ABOUT = "about"
        const val EXTRA_ACTION = "action"
        const val ACTION_IMPORT = "import"
        const val ACTION_EXPORT = "export"
    }
}

private const val REQ_LOCATION = 51
private const val REQ_NOTIF = 52
private const val REQ_EXPORT = 61
private const val REQ_IMPORT = 62

/** All settings, built in code as one preference screen with groups. */
class SettingsFragment : PreferenceFragment() {
    private var pendingSwitch: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferenceManager.sharedPreferencesName = SettingsStore.PREFS
        val ctx = activity
        val screen = preferenceManager.createPreferenceScreen(ctx)
        preferenceScreen = screen
        val is24h = android.text.format.DateFormat.is24HourFormat(ctx)

        screen.category("Units") {
            list("temp", "Temperature", listOf("C" to "Celsius (°C)", "F" to "Fahrenheit (°F)"))
            list("wind", "Wind speed", WindUnit.values().map { it.name to it.label })
            list("pressure", "Pressure", PressureUnit.values().map { it.name to it.label })
            list("precip", "Precipitation", listOf("MM" to "Millimetres (mm)", "IN" to "Inches (in)"))
            list("dist", "Visibility distance", listOf("KM" to "Kilometres (km)", "MI" to "Miles (mi)"))
            list("aqi", "Air quality index", AqiScale.values().map { it.name to it.label })
        }
        screen.category("Location") {
            switch("useCurrent", "Use current location", "Show the weather where you are as your first location").guard(REQ_LOCATION)
        }
        screen.category("Weather updates") {
            list("refreshHours", "Auto refresh", listOf("0" to "Never", "1" to "Every hour", "3" to "Every 3 hours", "6" to "Every 6 hours", "12" to "Every 12 hours"))
            list("model", "Forecast model", WEATHER_MODELS.entries.map { it.key to it.value })
        }
        screen.category("Notifications") {
            switch("statusBarTemp", "Temperature in status bar", "Keep the current temperature in the status bar").guard(REQ_NOTIF)
            switch("dailyNotif", "Daily forecast", "Get today's forecast every morning").guard(REQ_NOTIF)
            val fmt = DateTimeFormatter.ofPattern(if (is24h) "HH:mm" else "h:mm a")
            list("dailyNotifHour", "Daily forecast time", (5..22).map { it.toString() to LocalTime.of(it, 0).format(fmt) }).dependency = "dailyNotif"
            switch("alertNotif", "Severe weather alerts", "Official warnings from the US National Weather Service").guard(REQ_NOTIF)
        }
        screen.category("Connected devices") {
            val found = io.github.lionblaze55.aquilo.work.Gadgetbridge.installed(ctx)
            switch("gadgetbridge", "Send weather to Gadgetbridge",
                if (found.isEmpty()) "Gadgetbridge isn't installed. Weather will be sent once it is."
                else "Shares forecasts with your watch or band after every update")
            action("Send to Gadgetbridge now", if (found.isEmpty()) "No Gadgetbridge app found" else found.joinToString { it.substringAfterLast('.') }) {
                val n = io.github.lionblaze55.aquilo.work.Gadgetbridge.send(ctx, force = true)
                Toast.makeText(ctx, if (n > 0) "Weather sent to Gadgetbridge" else "Gadgetbridge isn't installed, or no weather has loaded yet", Toast.LENGTH_SHORT).show()
            }
        }
        screen.category("Display") {
            list("animations", "Animations", listOf(
                "FULL" to "Full: animated sky, rain, snow and motion",
                "REDUCED" to "Reduced: still sky and simple fades",
                "OFF" to "Off: no motion",
            )).summary = "%s"
            switch("showAlerts", "Show weather alerts", null)
            switch("moonMode", "Moon mode", "Open each location on the Moon: an animated phase, its cycle and details, then the weather")
            switch("moonLover", "Moon lover", "Adds this moon's traditional name, what the phase is good for with a small ritual, the moon's sign, the next festival on the Wheel of the Year, and correspondences. Shown in Moon mode, and when you tap the Moon card")
        }
        screen.category("Backup") {
            action("Export settings", "Save your settings and locations to a file") { export() }
            action("Import settings", "Restore settings and locations from a file") { import() }
        }
        screen.category("App updates") {
            switch("checkUpdates", "Check for updates when the app opens",
                "Shows a popup when a new version of Aquilo is out. Turn this back on if you chose \"Don't show again\"")
            action("Check for updates now", "You have version ${BuildConfigCompat.version(ctx)}") { checkForUpdate() }
        }
        screen.category("About") {
            action("About Aquilo", "Version ${BuildConfigCompat.version(ctx)}") {
                startActivity(Intent(ctx, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_ABOUT, true))
            }
        }
        when (activity.intent.getStringExtra(SettingsActivity.EXTRA_ACTION)) {
            SettingsActivity.ACTION_EXPORT -> export()
            SettingsActivity.ACTION_IMPORT -> import()
        }
    }

    // ---- app updates ----

    /** Runs the manual update check while Settings is open; cancelled when it closes. */
    private val updateScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

    /** The download dialog, closed with the screen so it can't outlive it. */
    private var downloadDialog: android.app.Dialog? = null

    override fun onDestroy() { downloadDialog?.dismiss(); downloadDialog = null; super.onDestroy(); updateScope.coroutineContext[kotlinx.coroutines.Job]?.cancel() }

    /** "Check for updates now": asks GitHub and offers the update in a dialog if there is one. */
    private fun checkForUpdate() {
        val ctx = activity
        Toast.makeText(ctx, "Checking for updates…", Toast.LENGTH_SHORT).show()
        updateScope.launch {
            val r = runCatching { io.github.lionblaze55.aquilo.data.AppUpdater.latest(ctx) }
            if (activity == null) return@launch
            if (r.isSuccess) io.github.lionblaze55.aquilo.data.AppUpdater.markChecked(ctx)
            val rel = r.getOrNull()
            when {
                r.isFailure -> Toast.makeText(ctx, "Couldn't reach GitHub. Check your connection and try again.", Toast.LENGTH_LONG).show()
                rel == null || !io.github.lionblaze55.aquilo.data.AppUpdater.isNewer(rel.version, BuildConfigCompat.version(ctx)) ->
                    Toast.makeText(ctx, "You're on the latest version (${BuildConfigCompat.version(ctx)})", Toast.LENGTH_LONG).show()
                else -> android.app.AlertDialog.Builder(ctx)
                    .setTitle("Aquilo ${rel.version} is available")
                    .setMessage("You have ${BuildConfigCompat.version(ctx)}.\n\n${rel.notes}")
                    .setPositiveButton("Update") { _, _ -> downloadUpdate(rel) }
                    .setNegativeButton("Later", null)
                    .show()
            }
        }
    }

    /** Downloads [rel] with a progress dialog, then opens Android's installer. */
    private fun downloadUpdate(rel: io.github.lionblaze55.aquilo.data.AppUpdater.Release) {
        val ctx = activity
        val bar = android.widget.ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val pad = (24 * ctx.resources.displayMetrics.density).toInt()
        val box = android.widget.FrameLayout(ctx).apply { setPadding(pad, pad / 2, pad, 0); addView(bar) }
        val dialog = android.app.AlertDialog.Builder(ctx).setTitle("Downloading ${rel.version}…").setView(box).setCancelable(false).show()
        downloadDialog = dialog
        updateScope.launch {
            val r = runCatching { io.github.lionblaze55.aquilo.data.AppUpdater.download(ctx, rel) { bar.progress = (it * 100).toInt() } }
            if (!isActive) return@launch   // Settings was closed; onDestroy has dealt with the dialog.
            dialog.dismiss(); downloadDialog = null
            r.onSuccess {
                if (!io.github.lionblaze55.aquilo.data.AppUpdater.install(ctx, it))
                    Toast.makeText(ctx, "Couldn't open Android's installer. You can get the update from the website.", Toast.LENGTH_LONG).show()
            }
                .onFailure { Toast.makeText(ctx, "Couldn't download the update. Try again.", Toast.LENGTH_LONG).show() }
        }
    }

    // ---- builders ----
    private inline fun PreferenceScreen.category(title: String, block: PreferenceCategory.() -> Unit) {
        val c = PreferenceCategory(activity).apply { this.title = title }
        addPreference(c); c.block()
    }

    /**
     * Adds a list setting with [options] as (stored value, label) pairs, showing the choice as its
     * summary.
     */
    private fun PreferenceCategory.list(key: String, title: String, options: List<Pair<String, String>>): ListPreference {
        val p = ListPreference(activity).apply {
            this.key = key; this.title = title; dialogTitle = title
            entryValues = options.map { it.first }.toTypedArray()
            entries = options.map { it.second }.toTypedArray()
            summary = "%s"
            isPersistent = true
        }
        addPreference(p)
        return p
    }

    /** Adds an on/off setting. */
    private fun PreferenceCategory.switch(key: String, title: String, summary: String?): SwitchPreference {
        val p = SwitchPreference(activity).apply {
            this.key = key; this.title = title; summary?.let { this.summary = it }
            isPersistent = true
        }
        addPreference(p)
        return p
    }

    /** Adds a row that runs [onClick] (export, import, links). */
    private fun PreferenceCategory.action(title: String, summary: String?, onClick: () -> Unit) {
        addPreference(Preference(activity).apply {
            this.title = title; summary?.let { this.summary = it }
            setOnPreferenceClickListener { onClick(); true }
        })
    }

    /** Ask for the needed permission before a switch can be turned on. */
    private fun SwitchPreference.guard(req: Int): SwitchPreference {
        setOnPreferenceChangeListener { pref, value ->
            if (value != true) return@setOnPreferenceChangeListener true
            val perms = when (req) {
                REQ_LOCATION -> if (LocationHelper.hasPermission(activity)) null
                    else arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                else -> if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS) else null
            } ?: return@setOnPreferenceChangeListener true
            pendingSwitch = pref.key
            requestPermissions(perms, req)
            false
        }
        return this
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        val key = pendingSwitch ?: return
        pendingSwitch = null
        if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
            (findPreference(key) as? SwitchPreference)?.isChecked = true
        } else {
            Toast.makeText(activity, "Permission is needed for this option", Toast.LENGTH_SHORT).show()
        }
    }

    // ---- backup ----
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
            REQ_EXPORT -> Backup.export(activity, uri).fold(
                { Toast.makeText(activity, "Settings and $it locations exported", Toast.LENGTH_SHORT).show() },
                { Toast.makeText(activity, "Couldn't export: ${it.message}", Toast.LENGTH_LONG).show() },
            )
            REQ_IMPORT -> Backup.import(activity, uri).fold(
                { Toast.makeText(activity, "Settings restored" + if (it > 0) " with $it locations" else "", Toast.LENGTH_SHORT).show(); activity.recreate() },
                { Toast.makeText(activity, "Couldn't import: ${it.message}", Toast.LENGTH_LONG).show() },
            )
        }
    }
}

/** About: version, data sources, licences and links. */
class AboutFragment : PreferenceFragment() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx = activity
        val screen = preferenceManager.createPreferenceScreen(ctx)
        preferenceScreen = screen
        /** Adds a group to the About screen. */
        fun cat(title: String) = PreferenceCategory(ctx).apply { this.title = title }.also { screen.addPreference(it) }
        /** Adds an About row that opens [url] when tapped, if given. */
        fun PreferenceCategory.item(title: String, summary: String, url: String? = null) = addPreference(Preference(ctx).apply {
            this.title = title; this.summary = summary
            url?.let { intent = Intent(Intent.ACTION_VIEW, Uri.parse(it)) }
        })
        cat("Aquilo").apply {
            item("Version ${BuildConfigCompat.version(ctx)}", "Named for Aquilo, the Roman north wind. Free and open-source weather: no ads, no trackers, no accounts.")
        }
        cat("Data sources").apply {
            item("Open-Meteo", "Forecasts, air quality, pollen and city search · CC BY 4.0", "https://open-meteo.com/")
            item("National Weather Service", "Official US weather alerts", "https://www.weather.gov/")
            item("RainViewer", "Precipitation radar · weather data by RainViewer", "https://www.rainviewer.com/")
            item("NASA GIBS", "Live and true-colour satellite imagery, Black Marble base map", "https://earthdata.nasa.gov/gibs")
            item("OpenStreetMap Nominatim", "Place names when the system geocoder isn't available", "https://nominatim.org/")
            item("Solar System Scope", "Moon surface map · CC BY 4.0", "https://www.solarsystemscope.com/textures/")
        }
        cat("Open-source licences").apply {
            fun notice(title: String, summary: String, text: String) = addPreference(Preference(ctx).apply {
                this.title = title; this.summary = summary
                setOnPreferenceClickListener {
                    android.app.AlertDialog.Builder(ctx).setTitle(title).setMessage(text).setPositiveButton(android.R.string.ok, null).show(); true
                }
            })
            notice("SunCalc", "BSD 2-Clause · sun and moon calculations", io.github.lionblaze55.aquilo.data.Licenses.SUNCALC)
            notice("Jetpack Compose, Glance, WorkManager, osmdroid", "Apache License 2.0", io.github.lionblaze55.aquilo.data.Licenses.APACHE)
        }
    }
}

/** Reads the app's version from the installed package (no generated BuildConfig needed). */
object BuildConfigCompat {
    /** The installed version name, like "1.2.16". */
    fun version(ctx: android.content.Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
}
