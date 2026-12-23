/*
 * Persistent settings (AppSettings) and saved places, backed by SharedPreferences and exposed
 * as StateFlows. Defaults live in AppSettings; the Motion enum is the Full/Reduced/Off animation setting.
 */
package io.github.lionblaze55.aquilo.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** How much the app animates: everything, a calmer set, or nothing (Settings › Display › Motion). */
enum class Motion(val label: String) { FULL("Full"), REDUCED("Reduced"), OFF("Off") }

/**
 * Every user setting, as one immutable value. Read it from [SettingsStore.flow]; change it with
 * [SettingsStore.update]. Defaults depend on the phone's region (see SettingsStore.load).
 */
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
    val model: String = "best_match",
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
}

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
 * Keeps [AppSettings] in SharedPreferences and publishes changes as a flow. The settings screen
 * writes the same file directly, so [reload] picks those changes up.
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _flow = MutableStateFlow(load())
    private val listeners = mutableListOf<(AppSettings, AppSettings) -> Unit>()

    // Keeps the flow in sync when the native settings screen writes the same prefs.
    private val prefListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> reload() }

    init { prefs.registerOnSharedPreferenceChangeListener(prefListener) }

    /**
     * Re-reads the settings file (after the native settings screen or an import changed it) and
     * notifies listeners if anything differs.
     */
    fun reload() {
        val old = _flow.value
        val new = load()
        if (new != old) {
            _flow.value = new
            listeners.forEach { it(old, new) }
        }
    }

    /** Called with (old, new) whenever settings change from anywhere. */
    fun onChange(l: (AppSettings, AppSettings) -> Unit) { listeners += l }
    val flow: StateFlow<AppSettings> = _flow.asStateFlow()
    val value: AppSettings get() = _flow.value

    /**
     * Reads every setting, falling back to region-based defaults (imperial units in the US, mph in
     * the UK).
     */
    private fun load(): AppSettings {
        val imperial = Locale.getDefault().country in setOf("US", "LR", "MM")
        val uk = Locale.getDefault().country == "GB"
        /** Reads an enum setting by name, or [def] if it's missing or no longer exists. */
        fun <E : Enum<E>> e(key: String, values: Array<E>, def: E): E =
            values.firstOrNull { it.name == prefs.getString(key, null) } ?: def
        return AppSettings(
            tempUnit = e("temp", TempUnit.values(), if (imperial) TempUnit.F else TempUnit.C),
            windUnit = e("wind", WindUnit.values(), if (imperial || uk) WindUnit.MPH else WindUnit.KMH),
            pressureUnit = e("pressure", PressureUnit.values(), if (imperial) PressureUnit.INHG else PressureUnit.HPA),
            precipUnit = e("precip", PrecipUnit.values(), if (imperial) PrecipUnit.IN else PrecipUnit.MM),
            distUnit = e("dist", DistUnit.values(), if (imperial || uk) DistUnit.MI else DistUnit.KM),
            aqiScale = e("aqi", AqiScale.values(), if (imperial) AqiScale.US else AqiScale.EU),
            useCurrentLocation = prefs.getBoolean("useCurrent", true),
            refreshHours = prefs.getString("refreshHours", "1")?.toIntOrNull() ?: 1,
            statusBarTemp = prefs.getBoolean("statusBarTemp", false),
            dailyNotification = prefs.getBoolean("dailyNotif", false),
            dailyNotificationHour = prefs.getString("dailyNotifHour", "7")?.toIntOrNull() ?: 7,
            alertNotifications = prefs.getBoolean("alertNotif", true),
            showAlerts = prefs.getBoolean("showAlerts", true),
            motion = e("animations", Motion.values(), if (prefs.getBoolean("animated", true)) Motion.FULL else Motion.REDUCED),
            model = prefs.getString("model", "best_match") ?: "best_match",
            onboarded = prefs.getBoolean("onboarded", false),
            gadgetbridge = prefs.getBoolean("gadgetbridge", true),
            moonMode = prefs.getBoolean("moonMode", false),
            moonLover = prefs.getBoolean("moonLover", false),
            checkUpdates = prefs.getBoolean("checkUpdates", true),
        )
    }

    /** Applies [block] to the current settings, saves the result and notifies listeners. */
    fun update(block: (AppSettings) -> AppSettings) {
        val s = block(_flow.value)
        prefs.edit()
            .putString("temp", s.tempUnit.name)
            .putString("wind", s.windUnit.name)
            .putString("pressure", s.pressureUnit.name)
            .putString("precip", s.precipUnit.name)
            .putString("dist", s.distUnit.name)
            .putString("aqi", s.aqiScale.name)
            .putBoolean("useCurrent", s.useCurrentLocation)
            .putString("refreshHours", s.refreshHours.toString())
            .putBoolean("statusBarTemp", s.statusBarTemp)
            .putBoolean("dailyNotif", s.dailyNotification)
            .putString("dailyNotifHour", s.dailyNotificationHour.toString())
            .putBoolean("alertNotif", s.alertNotifications)
            .putBoolean("showAlerts", s.showAlerts)
            .putString("animations", s.motion.name)
            .putString("model", s.model)
            .putBoolean("onboarded", s.onboarded)
            .putBoolean("gadgetbridge", s.gadgetbridge)
            .putBoolean("moonMode", s.moonMode)
            .putBoolean("moonLover", s.moonLover)
            .putBoolean("checkUpdates", s.checkUpdates)
            .apply()
        reload()
    }

    /**
     * Saves the defaults of any setting that isn't in the file yet, such as one added by an app
     * update. The settings screen reads the file, so a missing switch would look off even when its
     * default is on.
     */
    fun ensurePersisted() { if (KEYS.any { !prefs.contains(it) }) update { it } }

    /** Raw values, for backup. */
    fun exportMap(): Map<String, *> = prefs.all

    /** Writes settings from an imported backup (see Backup) back into the file, then reloads. */
    fun importMap(map: Map<String, Any?>) {
        val e = prefs.edit()
        map.forEach { (k, v) ->
            when (v) {
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putString(k, v.toString())
                is Number -> e.putString(k, v.toString())
                is String -> e.putString(k, v)
            }
        }
        e.apply()
        reload()
    }

    companion object {
        const val PREFS = "settings"

        /** Every key [update] writes. Add new settings here too, so [ensurePersisted] sees them. */
        internal val KEYS = listOf(
            "temp", "wind", "pressure", "precip", "dist", "aqi", "useCurrent", "refreshHours", "statusBarTemp",
            "dailyNotif", "dailyNotifHour", "alertNotif", "showAlerts", "animations", "model", "onboarded",
            "gadgetbridge", "moonMode", "moonLover", "checkUpdates",
        )
    }
}

/** The user's saved places and the current-location place, kept in SharedPreferences as JSON. */
class PlaceStore(context: Context) {
    private val prefs = context.getSharedPreferences("places", Context.MODE_PRIVATE)
    private val _saved = MutableStateFlow(loadList())
    private val _current = MutableStateFlow(loadCurrent())
    val saved: StateFlow<List<Place>> = _saved.asStateFlow()
    val current: StateFlow<Place?> = _current.asStateFlow()

    /** A place as a JSON object, for storage and backups. */
    private fun toJson(p: Place) = JSONObject()
        .put("id", p.id).put("name", p.name).put("region", p.region).put("country", p.country)
        .put("cc", p.countryCode).put("lat", p.lat).put("lon", p.lon)

    /** Reads a place back from [toJson]'s format. */
    private fun fromJson(o: JSONObject, current: Boolean = false) = Place(
        id = o.getString("id"), name = o.getString("name"), region = o.optString("region"),
        country = o.optString("country"), countryCode = o.optString("cc"),
        lat = o.getDouble("lat"), lon = o.getDouble("lon"), isCurrent = current,
    )

    /** The saved places list, or an empty list if it's missing or unreadable. */
    private fun loadList(): List<Place> = runCatching {
        val arr = JSONArray(prefs.getString("saved", "[]"))
        (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    /** The last known current-location place, if any. */
    private fun loadCurrent(): Place? = prefs.getString("current", null)?.let {
        runCatching { fromJson(JSONObject(it), current = true) }.getOrNull()
    }

    /** Saves the places list and publishes it. */
    private fun persist(list: List<Place>) {
        val arr = JSONArray(); list.forEach { arr.put(toJson(it)) }
        prefs.edit().putString("saved", arr.toString()).apply()
        _saved.value = list
    }

    /** Adds a place unless it's already saved (same id, or within about 1 km of one). */
    fun add(p: Place) {
        val list = _saved.value
        if (list.any { it.id == p.id || (kotlin.math.abs(it.lat - p.lat) < 0.01 && kotlin.math.abs(it.lon - p.lon) < 0.01) }) return
        persist(list + p)
    }

    /** Removes the places with these ids. */
    fun remove(ids: Set<String>) = persist(_saved.value.filterNot { it.id in ids })
    /** Replaces the whole list (used by backup import), dropping duplicates. */
    fun replaceAll(list: List<Place>) = persist(list.distinctBy { it.id })
    /** The saved places as a JSON array, for backups. */
    fun toJsonArray(): JSONArray = JSONArray().also { a -> _saved.value.forEach { a.put(toJson(it)) } }
    /** Reads places from a backup's JSON array. */
    fun fromJsonArray(a: JSONArray): List<Place> = (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
    /** Saves the list in a new order (drag to reorder on the locations screen). */
    fun reorder(list: List<Place>) = persist(list)

    /** Stores the device's current location as the special current-location place. */
    fun setCurrent(p: Place) {
        val c = p.copy(id = Place.CURRENT_ID, isCurrent = true)
        prefs.edit().putString("current", toJson(c).toString()).apply()
        _current.value = c
    }
}
