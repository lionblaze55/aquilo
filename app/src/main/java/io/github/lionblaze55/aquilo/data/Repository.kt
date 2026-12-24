/*
 * Fetches weather for a place and keeps a JSON copy on disk, so the app opens instantly with the
 * last forecast. One fetch per place at a time (a Mutex per place).
 */
package io.github.lionblaze55.aquilo.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Fetches and caches weather for places. Raw responses are kept on disk so the app,
 * widgets and notifications can all render instantly from the last good data.
 */
class WeatherRepository(private val context: Context, private val settings: SettingsStore) {

    private val mem = ConcurrentHashMap<String, WeatherBundle>()
    private val locks = ConcurrentHashMap<String, kotlinx.coroutines.sync.Mutex>()
    private val dir = File(context.filesDir, "weather").apply { mkdirs() }

    /** Cache file for a place id, with unsafe characters replaced. */
    private fun file(id: String) = File(dir, "${id.replace(Regex("[^A-Za-z0-9_\\-]"), "_")}.json")

    /**
     * The last saved forecast for a place, from memory or disk, or null if there isn't one (or the
     * place has moved since it was saved).
     */
    fun cached(place: Place): WeatherBundle? {
        mem[place.id]?.let { if (samePlace(it.place, place)) return it.copy(place = place) }
        val f = file(place.id)
        if (!f.exists()) return null
        return runCatching {
            val o = JSONObject(f.readText())
            val fc = o.getJSONObject("forecast")
            if (!samePlace(place, place.copy(lat = o.optDouble("lat", place.lat), lon = o.optDouble("lon", place.lon)))) return null
            Api.parseBundle(place, o.getLong("fetchedAt"), fc, o.optJSONObject("air"), o.optJSONObject("alerts"))
                .also { mem[place.id] = it }
        }.getOrNull()
    }

    /** Whether two places are close enough (about 5 km) to share a cached forecast. */
    private fun samePlace(a: Place, b: Place) = kotlin.math.abs(a.lat - b.lat) < 0.05 && kotlin.math.abs(a.lon - b.lon) < 0.05

    /**
     * Whether a forecast should be fetched again: missing, older than [maxAgeMin] minutes, or from
     * a
     * different forecast model than the one now chosen.
     */
    fun isStale(b: WeatherBundle?, maxAgeMin: Int = 15): Boolean =
        b == null || System.currentTimeMillis() - b.fetchedAt > maxAgeMin * 60_000L || b.model != settings.value.model

    /**
     * Refreshes a place and returns its new weather. Refreshes of the same place at the same time
     * share one download. [onForecast] gets the new forecast as soon as it's in, if air quality,
     * alerts or visibility are still on their way; until they arrive it carries the last ones.
     */
    suspend fun refresh(place: Place, force: Boolean = false, onForecast: (WeatherBundle) -> Unit = {}): Result<WeatherBundle> = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        locks.getOrPut(place.id) { kotlinx.coroutines.sync.Mutex() }.withLockCompat {
            val existing = cached(place)
            // Someone else finished a fetch while we waited for the lock: reuse it.
            if (existing != null && existing.fetchedAt >= startedAt - 2000 && !isStale(existing)) return@withLockCompat Result.success(existing)
            if (!force && !isStale(existing)) return@withLockCompat Result.success(existing!!)
            fetch(place, onForecast)
        }
    }

    /** Mutex.withLock that also works from an inline function returning from its caller. */
    private suspend inline fun <T> kotlinx.coroutines.sync.Mutex.withLockCompat(block: () -> T): T {
        lock(); try { return block() } finally { unlock() }
    }

    /** Runs the side requests, so a failed forecast doesn't have to wait for them to finish. */
    private val side = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Starts a side request. Gives null if it fails. */
    private fun request(url: String, accept: String = "application/json"): Deferred<JSONObject?> =
        side.async { runCatching { JSONObject(Api.get(url, accept)) }.getOrNull() }

    /**
     * Fetches forecast, air quality and alerts for a place at the same time, saves the raw
     * responses and returns the bundle. The alert service in particular can take many seconds, so
     * the forecast doesn't wait for it: see [refresh] for [onForecast].
     */
    private suspend fun fetch(place: Place, onForecast: (WeatherBundle) -> Unit): Result<WeatherBundle> {
        val model = settings.value.model
        val hasAlerts = Api.supportsNwsAlerts(place)
        val main = side.async { runCatching { Api.get(Api.forecastUrl(place.lat, place.lon, model)) } }
        val air = request(Api.airUrl(place.lat, place.lon))
        val alerts = if (hasAlerts) request(Api.alertsUrl(place.lat, place.lon), "application/geo+json") else null
        val before = saved(place)
        // Some models leave visibility out, and GFS fills it in. If that was so last time, ask for
        // both at once instead of finding out again.
        val last = before?.optJSONObject("forecast")
        var visibility = if (last?.optString("_visibilityFor") == model) request(Api.visibilityUrl(place.lat, place.lon)) else null
        return runCatching {
            val text = main.await().getOrThrow()
            val now = System.currentTimeMillis()
            val forecast = JSONObject(text).put("_model", model)
            val gap = Api.lacksVisibility(forecast)
            if (gap && visibility == null) visibility = request(Api.visibilityUrl(place.lat, place.lon))
            // If one of these requests failed, keep what the last refresh had. Otherwise one bad
            // connection would make an active weather warning disappear.
            val oldAir = keepPrevious(before, "air", now, 12 * HOUR)
            val oldAlerts = if (hasAlerts) keepPrevious(before, "alerts", now, 24 * HOUR) else null
            if (!air.isCompleted || alerts?.isCompleted == false || (gap && visibility?.isCompleted == false)) {
                val early = if (gap && last != null) JSONObject(text).put("_model", model).also { Api.mergeVisibility(it, last) } else forecast
                onForecast(Api.parseBundle(place, now, early,
                    (if (air.isCompleted) air.await() else null) ?: oldAir,
                    (if (alerts?.isCompleted == true) alerts.await() else null) ?: oldAlerts))
            }
            if (gap) {
                visibility?.await()?.let { Api.mergeVisibility(forecast, it) }
                forecast.put("_visibilityFor", model)
            }
            val freshAir = air.await()
            val airJ = freshAir ?: oldAir
            val freshAlerts = alerts?.await()
            val alertsJ = freshAlerts ?: oldAlerts
            val bundle = Api.parseBundle(place, now, forecast, airJ, alertsJ)
            val out = JSONObject().put("fetchedAt", now).put("lat", place.lat).put("lon", place.lon)
                .put("forecast", forecast)
            if (airJ != null) out.put("air", airJ).put("airAt", if (freshAir != null) now else responseTime(before, "air"))
            if (alertsJ != null) out.put("alerts", alertsJ).put("alertsAt", if (freshAlerts != null) now else responseTime(before, "alerts"))
            file(place.id).writeText(out.toString())
            mem[place.id] = bundle
            bundle
        }
    }

    /** The last saved responses for a place, or null if there are none or the place has moved. */
    private fun saved(place: Place): JSONObject? = runCatching {
        JSONObject(file(place.id).readText()).takeIf {
            samePlace(place, place.copy(lat = it.optDouble("lat", place.lat), lon = it.optDouble("lon", place.lon)))
        }
    }.getOrNull()

    /** Forgets a place's cached forecast (when the place is removed). */
    fun delete(id: String) {
        mem.remove(id)
        file(id).delete()
    }

    companion object {
        /** One hour in milliseconds. */
        private const val HOUR = 3_600_000L

        /** When the [key] response ("air" or "alerts") in saved responses was downloaded. */
        internal fun responseTime(before: JSONObject?, key: String): Long =
            before?.let { it.optLong("${key}At", it.optLong("fetchedAt")) } ?: 0L

        /**
         * The [key] response from the last refresh, to use when its request just failed. Null once
         * it's older than [maxAge]. Alerts past their own end time are dropped when parsed.
         */
        internal fun keepPrevious(before: JSONObject?, key: String, now: Long, maxAge: Long): JSONObject? =
            before?.optJSONObject(key)?.takeIf { now - responseTime(before, key) <= maxAge }
    }
}
