/*
 * Official weather warnings from the US National Weather Service
 * (https://www.weather.gov/documentation/services-web-api). US only. Free, no key.
 */
package io.github.lionblaze55.aquilo.data.services

import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.WeatherAlert
import java.time.OffsetDateTime
import org.json.JSONObject

/** Asks for active warnings and reads the answer. */
object WeatherAlerts {
    /** The format to ask for. */
    const val ACCEPT = "application/geo+json"

    /** The address of the warnings active at a point. */
    fun url(lat: Double, lon: Double) = "https://api.weather.gov/alerts/active?point=${coordinate(lat)},${coordinate(lon)}"

    /** Whether there are warnings for this place: the US and its territories. */
    fun covers(p: Place): Boolean =
        p.countryCode.equals("US", true) || p.countryCode.isBlank() && p.lat in 17.0..72.0 && p.lon in -180.0..-64.0

    /** Reads the warnings that haven't ended, most severe first. */
    fun read(json: JSONObject): List<WeatherAlert> = json.optJSONArray("features").objects()
        .mapNotNull { it.optJSONObject("properties") }
        .map { p ->
            WeatherAlert(
                id = p.text("id"),
                event = p.text("event"),
                headline = p.text("headline"),
                severity = p.text("severity"),
                description = unwrap(p.text("description")),
                instruction = p.text("instruction").replace("\n", " "),
                sender = p.text("senderName"),
                effective = seconds(p.text("onset").ifBlank { p.text("effective") }),
                // "ends" is when the weather is over. Many warnings leave it out and only have the
                // time the message itself expires.
                expires = seconds(p.text("ends").ifBlank { p.text("expires") }),
            )
        }
        .filter { it.expires == 0L || it.expires >= Clock.nowSec() }
        .sortedByDescending { severityRank(it.severity) }

    /** How serious a warning is, from 4 (extreme) to 0 (unknown). */
    fun severityRank(severity: String) = when (severity.lowercase()) { "extreme" -> 4; "severe" -> 3; "moderate" -> 2; "minor" -> 1; else -> 0 }

    /** Joins lines that were wrapped for a teleprinter, keeping the blank lines between paragraphs. */
    private fun unwrap(s: String) = s.split("\n\n").joinToString("\n\n") { it.replace("\n", " ") }

    /** Seconds since 1970 from a time like 2026-12-18T14:00:00-05:00, or 0 if there is none. */
    private fun seconds(s: String): Long = runCatching { OffsetDateTime.parse(s).toEpochSecond() }.getOrDefault(0L)
}
