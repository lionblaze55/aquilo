/*
 * State for the main UI: places, weather per place, refresh, search. On start it loads cached
 * weather off the main thread and paints the first skies (warmUp) before flagging `ready`.
 */
package io.github.lionblaze55.aquilo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lionblaze55.aquilo.AquiloApp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.LocationHelper
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.data.allPlaces
import io.github.lionblaze55.aquilo.data.attempt
import io.github.lionblaze55.aquilo.data.services.PlaceSearch
import io.github.lionblaze55.aquilo.ui.sky.Landscape
import io.github.lionblaze55.aquilo.ui.sky.MoonRender
import io.github.lionblaze55.aquilo.ui.sky.SkyArt
import io.github.lionblaze55.aquilo.ui.sky.skyArgs
import io.github.lionblaze55.aquilo.widget.WidgetUpdater
import io.github.lionblaze55.aquilo.work.Gadgetbridge
import io.github.lionblaze55.aquilo.work.Notifier
import io.github.lionblaze55.aquilo.work.Scheduler
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The state of the city search. */
sealed interface SearchState {
    /** Nothing typed yet. */
    data object Idle : SearchState
    /** Waiting for results. */
    data object Loading : SearchState
    /** Places found for the query. */
    data class Results(val places: List<Place>) : SearchState
    /** The search failed; [message] says why. */
    data class Error(val message: String) : SearchState
}

/**
 * Holds the places, their weather, errors and the search state for the main screens, and
 * runs the refreshes.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val settingsStore = AquiloApp.settings
    private val placeStore = AquiloApp.places
    private val repo = AquiloApp.repo

    val settings: StateFlow<AppSettings> = settingsStore.flow

    val places: StateFlow<List<Place>> = combine(settingsStore.flow, placeStore.current, placeStore.saved) { s, cur, saved ->
        (if (s.useCurrentLocation && cur != null) listOf(cur) else emptyList()) + saved
    }.stateIn(viewModelScope, SharingStarted.Eagerly, allPlaces())

    private val _weather = MutableStateFlow<Map<String, WeatherBundle>>(emptyMap())
    val weather = _weather.asStateFlow()

    private val _refreshing = MutableStateFlow<Set<String>>(emptySet())
    /** The ids of places waiting for a new forecast. */
    val refreshing = _refreshing.asStateFlow()

    private val _locating = MutableStateFlow(false)
    val locating = _locating.asStateFlow()

    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors = _errors.asStateFlow()

    val query = MutableStateFlow("")
    val search: StateFlow<SearchState> = query.debounce(300).transformLatest { q ->
        if (q.trim().length < 2) { emit(SearchState.Idle); return@transformLatest }
        emit(SearchState.Loading)
        emit(runCatching { PlaceSearch.byName(q) }.fold(
            { SearchState.Results(it) },
            { SearchState.Error("Couldn't search. Check your connection.") },
        ))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchState.Idle)

    private val _ready = MutableStateFlow(false)
    /** True once cached weather is loaded and its skies are painted, so the first frame is complete. */
    val ready = _ready.asStateFlow()

    init {
        viewModelScope.launch {
            places.collect { list ->
                // Parsing cached JSON can take tens of ms per place: keep it off the main thread.
                withContext(Dispatchers.Default) {
                    loadCaches(list)
                    if (!_ready.value) warmUp(list)
                }
                _ready.value = true
                list.filter { _weather.value[it.id] == null || repo.isStale(_weather.value[it.id]) }
                    .forEach { p -> launch { refreshOne(p, false) } }
            }
        }
    }

    /** Paint the skies and prepare art for what the first screen will show. */
    private fun warmUp(list: List<Place>) {
        attempt("prepare the sky") { SkyArt.warm() }
        list.take(3).forEach { p ->
            val b = _weather.value[p.id] ?: return@forEach
            attempt("paint the sky") {
                val a = b.skyArgs()
                Landscape.render(Conditions.sky(b.current.code), a.sunAlt, a.sunPos)
            }
        }
        if (settings.value.moonMode) attempt("prepare the moon") { MoonRender.warm(); MoonRender.disc(0.25f, 256); MoonRender.disc(0.25f, 512) }
    }

    /** Puts cached forecasts for these places on screen straight away, before any refresh. */
    private fun loadCaches(list: List<Place>) {
        val loaded = list.filter { _weather.value[it.id] == null }.mapNotNull { p -> repo.cached(p)?.let { p.id to it } }
        if (loaded.isNotEmpty()) _weather.update { cur -> loaded.filter { cur[it.first] == null }.toMap() + cur }
    }

    /**
     * Refreshes one place and records the result or the error. The place counts as refreshing until
     * its forecast is on screen; air quality and alerts may follow a little later.
     */
    private suspend fun refreshOne(p: Place, force: Boolean) {
        /** Puts new weather on screen. */
        fun show(b: WeatherBundle) {
            _weather.update { it + (p.id to b) }
            _errors.update { it - p.id }
            _refreshing.update { it - p.id }
        }
        if (force || repo.isStale(_weather.value[p.id])) _refreshing.update { it + p.id }
        try {
            repo.refresh(p, force, ::show).onSuccess(::show).onFailure {
                _errors.update { it + (p.id to "Couldn't update. Check your connection.") }
            }
        } finally {
            _refreshing.update { it - p.id }
        }
    }

    /** Refreshes every place; [force] ignores the cache age. */
    fun refreshAll(force: Boolean = true) {
        viewModelScope.launch {
            places.value.map { p -> async { refreshOne(p, force) } }.awaitAll()
            afterRefresh()
        }
        relocate()
    }

    /** Refreshes one place now. */
    fun refresh(p: Place) {
        viewModelScope.launch { refreshOne(p, true); afterRefresh() }
        if (p.isCurrent) relocate()
    }

    private var locateJob: Job? = null

    /**
     * Checks where the phone is and fetches the weather there if it has moved. Finding a location
     * can take 12 seconds indoors, so the weather for the last known place never waits for it.
     */
    private fun relocate() {
        if (!settings.value.useCurrentLocation || !LocationHelper.hasPermission(getApplication()) || locateJob?.isActive == true) return
        locateJob = viewModelScope.launch {
            if (locate()) placeStore.current.value?.let { refreshOne(it, true); afterRefresh() }
        }
    }

    /** Finds the device location and stores it as the "current" place. True if it has moved. */
    private suspend fun locate(): Boolean {
        _locating.value = true
        try {
            val ctx = getApplication<Application>()
            val loc = LocationHelper.current(ctx) ?: return false
            val prev = placeStore.current.value
            val moved = prev == null || abs(prev.lat - loc.latitude) > 0.02 || abs(prev.lon - loc.longitude) > 0.02
            if (moved) placeStore.setCurrent(LocationHelper.reverse(ctx, loc.latitude, loc.longitude))
            return moved
        } finally {
            _locating.value = false
        }
    }

    /** Called when the location permission dialog closes; finds the location if it was granted. */
    fun onLocationPermission(granted: Boolean) {
        settingsStore.update { it.copy(onboarded = true, useCurrentLocation = granted && it.useCurrentLocation) }
        if (granted) viewModelScope.launch {
            locate()
            placeStore.current.value?.let { refreshOne(it, true); afterRefresh() }
        }
    }

    /**
     * Called when the question about notifications is answered. After a no they're all turned off, so
     * Settings doesn't promise a warning that can't show up.
     */
    fun onNotificationPermission(granted: Boolean) {
        if (granted) afterRefresh()
        else updateSettings { it.copy(alertNotifications = false, dailyNotification = false, statusBarTemp = false) }
    }

    /** Saves a new place and fetches its weather. */
    fun addPlace(p: Place) {
        placeStore.add(p)
        viewModelScope.launch { refreshOne(p, true); afterRefresh() }
    }

    /** Removes places and their cached forecasts. */
    fun removePlaces(ids: Set<String>) {
        if (Place.CURRENT_ID in ids) settingsStore.update { it.copy(useCurrentLocation = false) }
        placeStore.remove(ids)
        ids.forEach { repo.delete(it) }
        _weather.value = _weather.value - ids
        afterRefresh()
    }

    /** Saves the saved places in a new order (the current-location place always stays first). */
    fun reorder(saved: List<Place>) = placeStore.reorder(saved.filterNot { it.isCurrent })

    /** Changes settings, then refreshes if the forecast model changed or current location was just
     * turned on; otherwise just redraws notification and widgets with the new units. */
    fun updateSettings(block: (AppSettings) -> AppSettings) {
        val before = settingsStore.value
        settingsStore.update(block)
        val after = settingsStore.value
        Scheduler.apply(getApplication())
        if (before.model != after.model) refreshAll(true)
        else afterRefresh()
        if (!before.useCurrentLocation && after.useCurrentLocation) refreshAll(true)
    }

    /** After a refresh: updates the notification, the widgets and Gadgetbridge. */
    private fun afterRefresh() {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.Default) {
            Notifier.updateAll(ctx)
            WidgetUpdater.updateAll(ctx)
            Gadgetbridge.send(ctx)
        }
    }
}
