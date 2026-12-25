/*
 * The saved places and the place the phone is in.
 */
package io.github.lionblaze55.aquilo.data

import android.content.Context
import io.github.lionblaze55.aquilo.AquiloApp
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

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
        if (list.any { it.id == p.id || (abs(it.lat - p.lat) < 0.01 && abs(it.lon - p.lon) < 0.01) }) return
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
