/*
 * Downloading from the weather services, and small helpers for reading their JSON.
 */
package io.github.lionblaze55.aquilo.data.services

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** The one place that talks to the internet for text. Map pictures have their own (ui/radar/TileStore.kt). */
object Http {
    const val USER_AGENT = "Aquilo-Weather/1.0 (FOSS Android app; github.com/lionblaze55)"

    /** Replaces the network in tests: takes the address and returns the body. */
    @Volatile internal var fakeNet: (suspend (String) -> String)? = null

    /**
     * Downloads [url] and returns the body as text. Throws an IOException when there's no connection
     * or the server answers with an error.
     *
     * A finished connection is left open for the next request to the same server, which saves
     * setting up a secure connection again. The connect timeout is short because Android tries each
     * of a server's addresses in turn, so one that doesn't answer would add all of it.
     */
    suspend fun get(url: String, accept: String = "application/json"): String = withContext(Dispatchers.IO) {
        fakeNet?.let { return@withContext it(url) }
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 6_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", accept)
            val code = conn.responseCode
            if (code !in 200..299) {
                val message = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException("HTTP $code ${message.take(200)}")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: IOException) {
            conn.disconnect()
            throw e
        }
    }
}

/** A coordinate with 4 decimals (about 10 m), so the same place always gives the same address. */
internal fun coordinate(d: Double) = String.format(Locale.US, "%.4f", d)

/** A number field, or [missing] when it's absent or null. */
internal fun JSONObject.number(key: String, missing: Double = Double.NaN) = if (isNull(key)) missing else optDouble(key, missing)

/** A number in an array, or [missing] when it's null. */
internal fun JSONArray.number(i: Int, missing: Double = Double.NaN) = if (isNull(i)) missing else optDouble(i, missing)

/** A text field, or "" when it's absent or null. (Android's own optString turns null into "null".) */
internal fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key)

/** This number, or [other] if it's missing (NaN). */
internal fun Double.orElse(other: Double) = if (isNaN()) other else this

/** The items of an array of objects. */
internal fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

/**
 * A table of values over time, the way Open-Meteo sends them: one list of times, and for each field a
 * list of values in the same order. A row is one hour or one day.
 */
internal class TimeTable(private val json: JSONObject) {
    val times: List<Long> = json.getJSONArray("time").let { t -> (0 until t.length()).map { t.getLong(it) } }
    private val columns = HashMap<String, JSONArray?>()

    /** The value of [field] in a row, or [missing] when the service left it out. */
    fun value(field: String, row: Int, missing: Double = Double.NaN): Double =
        columns.getOrPut(field) { json.optJSONArray(field) }?.number(row, missing) ?: missing
}
