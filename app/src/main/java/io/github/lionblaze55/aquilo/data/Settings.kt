/*
 * Every setting in the app.
 *
 * To add one:
 *   1. add a field with its default to [AppSettings];
 *   2. add a line for it to [ALL_SETTINGS], right below;
 *   3. add a row for it to the settings screen (settings/SettingsFragment.kt), using the same key.
 * SettingsTest fails if one of these is forgotten.
 */
package io.github.lionblaze55.aquilo.data

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How much the app animates: everything, a calmer set, or nothing (Settings › Display › Animations). */
enum class Motion(val label: String) { FULL("Full"), REDUCED("Reduced"), OFF("Off") }

/** Every setting, as one value that never changes. Read it from [SettingsStore], change it with [SettingsStore.update]. */
data class AppSettings(
    val tempUnit: TempUnit,
    val windUnit: WindUnit,
    val pressureUnit: PressureUnit,
    val precipUnit: PrecipUnit,
    val distUnit: DistUnit,
    val aqiScale: AqiScale,
    val useCurrentLocation: Boolean = true,
    val refreshHours: Int = 1,
    val statusBarTemp: Boolean = false,
    val dailyNotification: Boolean = false,
    val dailyNotificationHour: Int = 7,
    val alertNotifications: Boolean = true,
    val showAlerts: Boolean = true,
    val motion: Motion = Motion.FULL,
    /** Forecast model, one of [WEATHER_MODELS]. */
    val model: String = "best_match",
    /** The welcome screen has been completed. */
    val onboarded: Boolean = false,
    val gadgetbridge: Boolean = true,
    val moonMode: Boolean = false,
    /** Moon mode extras: moon names, phase meanings and rituals, moon sign, Wheel of the Year. */
    val moonLover: Boolean = false,
    /** Check GitHub for a new version of Aquilo when the app opens (see AppUpdater). */
    val checkUpdates: Boolean = true,
) {
    /** Animated sky only at full motion. */
    val animatedBackground: Boolean get() = motion == Motion.FULL

    companion object {
        /** The settings of a new install: units depend on the phone's region. */
        fun defaults(locale: Locale = Locale.getDefault()): AppSettings {
            val us = locale.country in setOf("US", "LR", "MM")
            val uk = locale.country == "GB"
            return AppSettings(
                tempUnit = if (us) TempUnit.F else TempUnit.C,
                windUnit = if (us || uk) WindUnit.MPH else WindUnit.KMH,
                pressureUnit = if (us) PressureUnit.INHG else PressureUnit.HPA,
                precipUnit = if (us) PrecipUnit.IN else PrecipUnit.MM,
                distUnit = if (us || uk) DistUnit.MI else DistUnit.KM,
                aqiScale = if (us) AqiScale.US else AqiScale.EU,
            )
        }
    }
}

/**
 * How each setting is saved: its key in the file, then how to read it from and put it into
 * [AppSettings]. Never change a key or people lose what they had chosen.
 */
internal val ALL_SETTINGS: List<Setting<*>> = listOf(
    choice("temp", TempUnit.values(), { tempUnit }, { copy(tempUnit = it) }),
    choice("wind", WindUnit.values(), { windUnit }, { copy(windUnit = it) }),
    choice("pressure", PressureUnit.values(), { pressureUnit }, { copy(pressureUnit = it) }),
    choice("precip", PrecipUnit.values(), { precipUnit }, { copy(precipUnit = it) }),
    choice("dist", DistUnit.values(), { distUnit }, { copy(distUnit = it) }),
    choice("aqi", AqiScale.values(), { aqiScale }, { copy(aqiScale = it) }),
    switch("useCurrent", { useCurrentLocation }, { copy(useCurrentLocation = it) }),
    number("refreshHours", { refreshHours }, { copy(refreshHours = it) }),
    switch("statusBarTemp", { statusBarTemp }, { copy(statusBarTemp = it) }),
    switch("dailyNotif", { dailyNotification }, { copy(dailyNotification = it) }),
    number("dailyNotifHour", { dailyNotificationHour }, { copy(dailyNotificationHour = it) }),
    switch("alertNotif", { alertNotifications }, { copy(alertNotifications = it) }),
    switch("showAlerts", { showAlerts }, { copy(showAlerts = it) }),
    choice("animations", Motion.values(), { motion }, { copy(motion = it) }),
    text("model", { model }, { copy(model = it) }),
    switch("onboarded", { onboarded }, { copy(onboarded = it) }),
    switch("gadgetbridge", { gadgetbridge }, { copy(gadgetbridge = it) }),
    switch("moonMode", { moonMode }, { copy(moonMode = it) }),
    switch("moonLover", { moonLover }, { copy(moonLover = it) }),
    switch("checkUpdates", { checkUpdates }, { copy(checkUpdates = it) }),
)

/**
 * One setting in the settings file. Switches are saved as booleans and everything else as text,
 * because that's what Android's settings screens use.
 */
internal class Setting<T : Any>(
    val key: String,
    private val get: AppSettings.() -> T,
    private val set: AppSettings.(T) -> AppSettings,
    private val parse: (String) -> T?,
    private val format: (T) -> String = { it.toString() },
) {
    /** [s] with this setting as it is in the file. Missing or unreadable values leave it as it was. */
    fun load(file: SharedPreferences, s: AppSettings): AppSettings {
        val saved = file.all[key] ?: return s
        return parse(saved.toString())?.let { s.set(it) } ?: s
    }

    /** Writes this setting's value in [s] to the file. */
    fun save(file: SharedPreferences.Editor, s: AppSettings) {
        val value = s.get()
        if (value is Boolean) file.putBoolean(key, value) else file.putString(key, format(value))
    }
}

/** An on/off setting. */
private fun switch(key: String, get: AppSettings.() -> Boolean, set: AppSettings.(Boolean) -> AppSettings) =
    Setting(key, get, set, { it.toBooleanStrictOrNull() })

/** A whole number. */
private fun number(key: String, get: AppSettings.() -> Int, set: AppSettings.(Int) -> AppSettings) =
    Setting(key, get, set, { it.toIntOrNull() })

/** Free text, or an id from a list. */
private fun text(key: String, get: AppSettings.() -> String, set: AppSettings.(String) -> AppSettings) =
    Setting(key, get, set, { it })

/** One of an enum's [options], saved by name. */
private fun <E : Enum<E>> choice(key: String, options: Array<E>, get: AppSettings.() -> E, set: AppSettings.(E) -> AppSettings) =
    Setting(key, get, set, { name -> options.firstOrNull { it.name == name } }, { it.name })

/** Forecast models offered by Open-Meteo. */
val WEATHER_MODELS = linkedMapOf(
    "best_match" to "Best match (recommended)",
    "ecmwf_ifs025" to "ECMWF IFS (Europe)",
    "gfs_seamless" to "NOAA GFS + HRRR (US)",
    "icon_seamless" to "DWD ICON (Germany)",
    "gem_seamless" to "GEM (Canada)",
    "meteofrance_seamless" to "Météo-France ARPEGE/AROME",
    "ukmo_seamless" to "UK Met Office",
    "jma_seamless" to "JMA (Japan)",
    "metno_seamless" to "MET Norway (Nordics)",
    "knmi_seamless" to "KNMI Harmonie (Netherlands)",
    "dmi_seamless" to "DMI Harmonie (Denmark)",
    "bom_access_global" to "BOM ACCESS (Australia)",
    "cma_grapes_global" to "CMA GRAPES (China)",
)

/**
 * Holds the current [AppSettings] and saves changes. Android's settings screen writes to the same
 * file by itself, and those changes are picked up too.
 */
class SettingsStore(context: Context) {
    private val file = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _flow = MutableStateFlow(load())
    private val listeners = mutableListOf<(AppSettings, AppSettings) -> Unit>()

    /** The settings, for screens that should redraw when they change. */
    val flow: StateFlow<AppSettings> = _flow.asStateFlow()

    /** The settings right now. */
    val value: AppSettings get() = _flow.value

    // Kept in a field because Android only holds on to listeners weakly.
    private val fileListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> reload() }

    init { file.registerOnSharedPreferenceChangeListener(fileListener) }

    /** Calls [listener] with the old and new settings after every change. */
    fun onChange(listener: (AppSettings, AppSettings) -> Unit) { listeners += listener }

    /** Changes settings, for example `update { it.copy(moonMode = true) }`. */
    fun update(change: (AppSettings) -> AppSettings) {
        save(change(value))
        reload()
    }

    /**
     * Saves the defaults of settings that aren't in the file yet, such as one added by an app update.
     * The settings screen reads the file, so a missing switch would look off even if its default is on.
     */
    fun saveMissing() { if (ALL_SETTINGS.any { !file.contains(it.key) }) save(value) }

    /** Everything in the settings file, for a backup. */
    fun export(): Map<String, *> = file.all

    /** Puts settings from a backup back. Unknown ones are ignored when they're read. */
    fun import(values: Map<String, Any?>) {
        val e = file.edit()
        values.forEach { (key, v) -> if (v is Boolean) e.putBoolean(key, v) else if (v is String || v is Number) e.putString(key, v.toString()) }
        e.apply()
        reload()
    }

    /** Reads the file and tells everyone if something is different. */
    private fun reload() {
        val old = value
        val new = load()
        if (new == old) return
        _flow.value = new
        listeners.forEach { it(old, new) }
    }

    /** Reads every setting, starting from the defaults. */
    private fun load(): AppSettings {
        var start = AppSettings.defaults()
        // Early versions only had an on/off switch for animations.
        if (!file.getBoolean("animated", true)) start = start.copy(motion = Motion.REDUCED)
        return ALL_SETTINGS.fold(start) { s, setting -> setting.load(file, s) }
    }

    /** Writes every setting. */
    private fun save(s: AppSettings) {
        val e = file.edit()
        ALL_SETTINGS.forEach { it.save(e, s) }
        e.apply()
    }

    companion object {
        /** The name of the settings file. */
        const val FILE = "settings"
    }
}
