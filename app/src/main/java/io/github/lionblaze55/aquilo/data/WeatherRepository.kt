/*
 * Gets the weather for a place and keeps the last answers on disk, so the app, widgets and
 * notifications can always show something straight away.
 *
 * The services themselves are in data/services/. A refresh asks all of them at the same time.
 */
package io.github.lionblaze55.aquilo.data

import android.content.Context
import io.github.lionblaze55.aquilo.data.services.AirQualityService
import io.github.lionblaze55.aquilo.data.services.Http
import io.github.lionblaze55.aquilo.data.services.OpenMeteo
import io.github.lionblaze55.aquilo.data.services.Visibility
import io.github.lionblaze55.aquilo.data.services.WeatherAlerts
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The weather for every place: the last known from [cached], or a new download from [refresh]. */
class WeatherRepository(context: Context, private val settings: SettingsStore) {
    private val memory = ConcurrentHashMap<String, WeatherBundle>()
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val folder = File(context.filesDir, "weather").apply { mkdirs() }

    /** Runs the downloads, so a failed forecast doesn't have to wait for the others to finish. */
    private val downloads = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The last weather for a place, or null if there is none or the place has moved. */
    fun cached(place: Place): WeatherBundle? {
        memory[place.id]?.let { if (samePlace(it.place, place)) return it.copy(place = place) }
        return runCatching { saved(place)?.toBundle(place) }.getOrNull()?.also { memory[place.id] = it }
    }

    /** Whether the weather should be fetched again: missing, too old, or from another model than the one chosen now. */
    fun isStale(b: WeatherBundle?, maxAgeMin: Int = 15): Boolean =
        b == null || Clock.nowMs() - b.fetchedAt > maxAgeMin * 60_000L || b.model != settings.value.model

    /**
     * Downloads the weather for a place if it's stale, or in any case with [force]. Two refreshes of
     * the same place at once share one download.
     *
     * [onForecast] gets the new forecast as soon as it's in, if air quality, alerts or visibility are
     * still on their way. Until they arrive it carries the last ones.
     */
    suspend fun refresh(place: Place, force: Boolean = false, onForecast: (WeatherBundle) -> Unit = {}): Result<WeatherBundle> =
        withContext(Dispatchers.IO) {
            val startedAt = Clock.nowMs()
            locks.getOrPut(place.id) { Mutex() }.withLock {
                val last = cached(place)
                val justFetched = last != null && last.fetchedAt >= startedAt - 2000
                if (last != null && !isStale(last) && (!force || justFetched)) Result.success(last)
                else runCatching { download(place, onForecast) }
            }
        }

    /** Forgets a place's weather (when the place is removed). */
    fun delete(id: String) {
        memory.remove(id)
        file(id).delete()
    }

    /** Asks every service about a place, saves the answers and returns the weather. */
    private suspend fun download(place: Place, onForecast: (WeatherBundle) -> Unit): WeatherBundle {
        val model = settings.value.model
        val hasAlerts = WeatherAlerts.covers(place)
        val forecastText = downloads.async { runCatching { Http.get(OpenMeteo.url(place.lat, place.lon, model)) } }
        val air = ask(AirQualityService.url(place.lat, place.lon))
        val alerts = if (hasAlerts) ask(WeatherAlerts.url(place.lat, place.lon), WeatherAlerts.ACCEPT) else null
        val last = saved(place)
        // If this model left visibility out last time, ask for it now instead of finding out again.
        var visibility = if (last?.visibilityFilledFor == model) ask(Visibility.url(place.lat, place.lon)) else null

        val text = forecastText.await().getOrThrow()
        val now = Clock.nowMs()
        val forecast = JSONObject(text).put("_model", model)
        val noVisibility = Visibility.isMissing(forecast)
        if (noVisibility && visibility == null) visibility = ask(Visibility.url(place.lat, place.lon))

        // When a request fails, the last answer is kept for a while. Otherwise one bad connection
        // would make an active weather warning disappear.
        val lastAir = last?.air?.ifNewerThan(12 * HOUR, now)
        val lastAlerts = if (hasAlerts) last?.alerts?.ifNewerThan(24 * HOUR, now) else null

        val waiting = !air.isCompleted || alerts?.isCompleted == false || (noVisibility && visibility?.isCompleted == false)
        if (waiting) {
            val early = JSONObject(text).put("_model", model)
            if (noVisibility && last != null) Visibility.fill(early, last.forecast)
            onForecast(SavedWeather(now, early, air.ready(now) ?: lastAir, alerts?.ready(now) ?: lastAlerts).toBundle(place))
        }

        if (noVisibility) {
            visibility?.await()?.let { Visibility.fill(forecast, it) }
            forecast.put(SavedWeather.VISIBILITY_FILLED, model)
        }
        val result = SavedWeather(now, forecast, air.answer(now) ?: lastAir, alerts?.answer(now) ?: lastAlerts)
        file(place.id).writeText(result.toJson(place).toString())
        return result.toBundle(place).also { memory[place.id] = it }
    }

    /** Starts a request that may fail: it gives null then. */
    private fun ask(url: String, accept: String = "application/json"): Deferred<JSONObject?> =
        downloads.async { runCatching { JSONObject(Http.get(url, accept)) }.getOrNull() }

    /** Waits for an answer. */
    private suspend fun Deferred<JSONObject?>.answer(now: Long) = await()?.let { SavedAnswer(it, now) }

    /** The answer if it's already in. */
    private suspend fun Deferred<JSONObject?>.ready(now: Long) = if (isCompleted) answer(now) else null

    /** The file that holds a place's last answers. */
    private fun file(id: String) = File(folder, "${id.replace(Regex("[^A-Za-z0-9_\\-]"), "_")}.json")

    /** The last answers for a place, or null if there are none or the place has moved. */
    private fun saved(place: Place): SavedWeather? = runCatching {
        val json = JSONObject(file(place.id).readText())
        val savedFor = place.copy(lat = json.optDouble("lat", place.lat), lon = json.optDouble("lon", place.lon))
        if (samePlace(place, savedFor)) SavedWeather.fromJson(json) else null
    }.getOrNull()

    /** Whether two places are close enough (about 5 km) to share a forecast. */
    private fun samePlace(a: Place, b: Place) = abs(a.lat - b.lat) < 0.05 && abs(a.lon - b.lon) < 0.05

    private companion object {
        /** One hour in milliseconds. */
        const val HOUR = 3_600_000L
    }
}
