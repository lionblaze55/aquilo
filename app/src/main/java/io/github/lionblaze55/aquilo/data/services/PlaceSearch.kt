/*
 * Finding places: city search by name from Open-Meteo, and the name of a location from
 * OpenStreetMap's Nominatim. Free, no key.
 */
package io.github.lionblaze55.aquilo.data.services

import io.github.lionblaze55.aquilo.data.Place
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** City search, and naming a location. */
object PlaceSearch {
    /** Places whose name matches [query]. Throws when there's no connection. */
    suspend fun byName(query: String): List<Place> {
        val name = URLEncoder.encode(query.trim(), "UTF-8")
        val language = Locale.getDefault().language
        val json = JSONObject(Http.get("https://geocoding-api.open-meteo.com/v1/search?name=$name&count=20&language=$language&format=json"))
        return json.optJSONArray("results").objects().map { o ->
            Place(
                id = "om_" + o.optLong("id", (o.getDouble("latitude") * 1e4).toLong()),
                name = o.getString("name"),
                region = o.text("admin1"),
                country = o.text("country"),
                countryCode = o.text("country_code"),
                lat = o.getDouble("latitude"),
                lon = o.getDouble("longitude"),
            )
        }
    }

    /**
     * The town at a location, or null if it can't be found. Only used when Android's own geocoder
     * isn't available: Nominatim is run by volunteers and asks apps to go easy on it.
     */
    suspend fun nameOf(lat: Double, lon: Double): Place? = runCatching {
        val language = Locale.getDefault().language
        val o = JSONObject(Http.get("https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${coordinate(lat)}&lon=${coordinate(lon)}&zoom=10&accept-language=$language"))
        val a = o.getJSONObject("address")
        val name = listOf("city", "town", "village", "municipality", "hamlet", "suburb", "county")
            .map { a.text(it) }.firstOrNull { it.isNotBlank() } ?: o.text("name")
        Place(Place.CURRENT_ID, name, a.text("state"), a.text("country"), a.text("country_code").uppercase(), lat, lon, isCurrent = true)
    }.getOrNull()
}
