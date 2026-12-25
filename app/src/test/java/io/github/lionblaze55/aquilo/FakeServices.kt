/*
 * Pretend weather services, so tests never use the internet.
 */
package io.github.lionblaze55.aquilo

import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.services.Http
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/** What each service would answer. Point [Http.fakeNet] at [answer]. */
object FakeServices {
    /** The service an address belongs to. */
    fun nameOf(url: String) = when {
        "air-quality" in url -> "air"
        "weather.gov" in url -> "alerts"
        "geocoding" in url -> "search"
        "rainviewer" in url -> "radar"
        "gfs_seamless" in url -> "visibility"
        else -> "forecast"
    }

    /** A service's answer. With [visibility] false the forecast leaves it out, as some models do. */
    fun answer(url: String, visibility: Boolean = true): String = when (nameOf(url)) {
        "air" -> """{"current":{"us_aqi":42}}"""
        "alerts" -> """{"features":[]}"""
        "search" -> """{"results":[{"id":2,"name":"Oswego","latitude":43.45,"longitude":-76.5,"country":"United States","country_code":"US","admin1":"New York"}]}"""
        "radar" -> """{"host":"https://example.org","radar":{"past":[{"time":${Clock.nowSec()},"path":"/now"}],"nowcast":[]}}"""
        "visibility" -> forecast(url, true)
        else -> forecast(url, visibility)
    }

    /** A forecast with every value that [url] asks for, starting yesterday in New York. Almost everything is 10. */
    private fun forecast(url: String, visibility: Boolean): String {
        val zone = ZoneId.of("America/New_York")
        val start = Instant.ofEpochSecond(Clock.nowSec()).atZone(zone).toLocalDate().minusDays(1).atStartOfDay(zone).toEpochSecond()
        /** The names listed after [key] in the address. */
        fun names(key: String) = url.substringAfter("&$key=").substringBefore("&").split(",")
        /** The value called [name] at step [i]. */
        fun value(name: String, i: Int): Any = when (name) {
            "visibility" -> if (visibility) 10 else JSONObject.NULL
            "sunrise" -> start + i * 86400L + 28000
            "sunset" -> start + i * 86400L + 61000
            else -> 10
        }
        /** A table of [n] rows, [step] seconds apart. */
        fun table(key: String, n: Int, step: Long) = JSONObject().put("time", JSONArray((0 until n).map { start + it * step }))
            .also { table -> names(key).forEach { name -> table.put(name, JSONArray((0 until n).map { value(name, it) })) } }
        val current = JSONObject().put("time", Clock.nowSec())
        names("current").forEach { current.put(it, value(it, 0)) }
        return JSONObject().put("timezone", "America/New_York").put("utc_offset_seconds", -18000).put("current", current)
            .put("hourly", table("hourly", 360, 3600)).apply { if ("&daily=" in url) put("daily", table("daily", 15, 86400)) }.toString()
    }
}
