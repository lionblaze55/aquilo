/*
 * Shows the open screen, and moves between screens.
 */
package io.github.lionblaze55.aquilo.ui.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.lionblaze55.aquilo.AquiloApp
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.AlertsScreen
import io.github.lionblaze55.aquilo.ui.EaseOutSmooth
import io.github.lionblaze55.aquilo.ui.LocalMotion
import io.github.lionblaze55.aquilo.ui.LocationsScreen
import io.github.lionblaze55.aquilo.ui.MainViewModel
import io.github.lionblaze55.aquilo.ui.SearchScreen
import io.github.lionblaze55.aquilo.ui.UpdatePrompt
import io.github.lionblaze55.aquilo.ui.day.DayScreen
import io.github.lionblaze55.aquilo.ui.effectiveMotion
import io.github.lionblaze55.aquilo.ui.home.HomeScreen
import io.github.lionblaze55.aquilo.ui.home.WelcomeScreen
import io.github.lionblaze55.aquilo.ui.moon.MoonScreen
import io.github.lionblaze55.aquilo.ui.radar.RadarScreen
import io.github.lionblaze55.aquilo.ui.tiles.TileScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * The app: shows the open screen and slides between screens. [openPlace] is a place that a widget or
 * notification wants to show, and [setBars] picks white (true) or automatic system bar icons.
 */
@Composable
fun AppRoot(vm: MainViewModel, openPlace: MutableStateFlow<String?>, setBars: (Boolean) -> Unit) {
    val nav = rememberSaveable(saver = Navigator.Saver) { Navigator(listOf(if (AquiloApp.settings.value.onboarded) Screen.Home else Screen.Welcome)) }
    val places by vm.places.collectAsState()
    val settings by vm.settings.collectAsState()
    val pager = rememberPagerState { places.size.coerceAtLeast(1) }
    // The main screen is gone while another one is open. This remembers how far it was scrolled.
    val keeper = rememberSaveableStateHolder()
    /** Goes to the main screen to show another place, from the top. Going back is nav.back(), which keeps the scroll position. */
    fun freshHome() { if (nav.current != Screen.Home) keeper.removeState(HOME_KEY); nav.home() }

    val askForLocation = rememberLocationRequest(vm) { allowed ->
        if (nav.current == Screen.Welcome) nav.leaveWelcome(if (allowed) null else Screen.Search)
    }

    // This runs here and not in a screen, because a screen's own work stops when it closes.
    val scope = rememberCoroutineScope()
    /** Goes to a page on the main screen. */
    fun showPage(page: Int) { freshHome(); scope.launch { pager.scrollToPage(page) } }

    RefreshOnReturn(vm)
    AskForNotifications(vm, settings, places, onHome = nav.current == Screen.Home)
    // A widget or notification was tapped: go to its place once it's in the list.
    val target by openPlace.collectAsState()
    LaunchedEffect(target, places) {
        val page = places.indexOfFirst { it.id == target }
        if (page < 0) return@LaunchedEffect
        freshHome()
        pager.scrollToPage(page)
        // Last, since it starts this over and would cut the scroll short.
        openPlace.value = null
    }
    LaunchedEffect(nav.current) { setBars(nav.current.isOverSky) }
    BackHandler(nav.canGoBack) { nav.back() }

    val motion = effectiveMotion(LocalContext.current, settings.motion)
    CompositionLocalProvider(LocalMotion provides motion) {
        AnimatedContent(nav.current, transitionSpec = { screenChange(motion, nav.forward) }, label = "screen") { screen ->
            ScreenContent(screen, vm, nav, pager, keeper, askForLocation, ::showPage) { freshHome(); openPlace.value = it }
        }
        // The popup for a new version (see data/AppUpdater.kt).
        UpdatePrompt(settings) { vm.updateSettings { it.copy(checkUpdates = false) } }
    }
}

/** The name that the main screen's scroll position is kept under. */
private const val HOME_KEY = "home"

/** Screens drawn over a dark sky or map, which need white system bar icons. */
private val Screen.isOverSky get() = this !is Screen.Locations && this !is Screen.Search && this !is Screen.Alerts

/** Refreshes old forecasts whenever the app comes back to the screen. */
@Composable
private fun RefreshOnReturn(vm: MainViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_START && vm.settings.value.onboarded) vm.refreshAll(false) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}

/** How one screen changes into another. */
private fun screenChange(motion: Motion, forward: Boolean): ContentTransform {
    val side = if (forward) 1 else -1
    return when (motion) {
        Motion.OFF -> EnterTransition.None togetherWith ExitTransition.None
        Motion.REDUCED -> fadeIn(tween(180)) togetherWith fadeOut(tween(120))
        Motion.FULL -> (slideInHorizontally(tween(420, easing = EaseOutSmooth)) { side * it / 5 } + fadeIn(tween(300,
            easing = EaseOutSmooth))) togetherWith
            (slideOutHorizontally(tween(420, easing = EaseOutSmooth)) { -side * it / 8 } + fadeOut(tween(220)))
    }
}

/**
 * The screen to show. [showPage] goes to a page on the main screen, and [openPlace] to a place as
 * soon as it's in the list. [keeper] remembers the main screen while it's closed.
 */
@Composable
private fun ScreenContent(
    s: Screen, vm: MainViewModel, nav: Navigator, pager: PagerState, keeper: SaveableStateHolder,
    askForLocation: () -> Unit, showPage: (Int) -> Unit, openPlace: (String) -> Unit,
) {
    val settings by vm.settings.collectAsState()
    when (s) {
        Screen.Home -> keeper.SaveableStateProvider(HOME_KEY) { HomeScreen(vm, pager, rememberHomeActions(vm, nav)) }
        Screen.Locations -> LocationsScreen(vm, onBack = nav::back, onOpen = showPage, onAdd = { nav.open(Screen.Search) })
        Screen.Search -> SearchScreen(
            vm, onBack = nav::back,
            onPicked = { openPlace(it.id) },
            onUseCurrent = { vm.updateSettings { it.copy(useCurrentLocation = true) }; askForLocation(); showPage(0) },
        )
        Screen.Welcome -> WelcomeScreen(
            onContinue = askForLocation,
            onSearchInstead = {
                vm.updateSettings { it.copy(onboarded = true, useCurrentLocation = false) }
                nav.leaveWelcome(Screen.Search)
            },
        )
        is Screen.Radar -> {
            val place = vm.places.collectAsState().value.firstOrNull { it.id == s.placeId }
            if (place != null) RadarScreen(place, nav::back) else CloseSelf(nav, s)
        }
        is Screen.Day -> WithWeather(vm, s.placeId, nav, s) { DayScreen(it, settings, s.index, nav::back) }
        is Screen.Alerts -> WithWeather(vm, s.placeId, nav, s) { AlertsScreen(it, nav::back) }
        is Screen.Tile -> WithWeather(vm, s.placeId, nav, s) { TileScreen(it, settings, s.kind, nav::back) }
        is Screen.Moon -> WithWeather(vm, s.placeId, nav, s) { MoonScreen(it, settings, nav::back) }
    }
}

/** Shows [content] with a place's weather, or closes [screen] if it's gone (the place was deleted). */
@Composable
private fun WithWeather(vm: MainViewModel, placeId: String, nav: Navigator, screen: Screen, content: @Composable (WeatherBundle) -> Unit) {
    val weather by vm.weather.collectAsState()
    weather[placeId]?.let { content(it) } ?: CloseSelf(nav, screen)
}

/** Closes a screen that has nothing to show. */
@Composable
private fun CloseSelf(nav: Navigator, screen: Screen) = LaunchedEffect(Unit) { nav.close(screen) }
