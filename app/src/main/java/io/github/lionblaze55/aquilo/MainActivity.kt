/*
 * The single activity for the main app. Hosts the Compose UI (AppRoot) and its screen
 * transitions, handles links from widgets and notifications, and holds the first frame until
 * cached weather and skies are ready (see onCreate) so the app never assembles itself on screen.
 */
package io.github.lionblaze55.aquilo

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.lionblaze55.aquilo.data.LocationHelper
import io.github.lionblaze55.aquilo.ui.AlertsScreen
import io.github.lionblaze55.aquilo.ui.AquiloTheme
import io.github.lionblaze55.aquilo.ui.DayDetailScreen
import io.github.lionblaze55.aquilo.ui.HomeActions
import io.github.lionblaze55.aquilo.ui.HomeScreen
import io.github.lionblaze55.aquilo.ui.LocationsScreen
import io.github.lionblaze55.aquilo.ui.MainViewModel
import io.github.lionblaze55.aquilo.ui.radar.RadarScreen
import io.github.lionblaze55.aquilo.ui.SearchScreen
import io.github.lionblaze55.aquilo.ui.WelcomeScreen
import io.github.lionblaze55.aquilo.data.Backup
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The screens the app can show. The back stack in AppRoot is a list of these. */
sealed interface Screen {
    /** The weather pages. */
    data object Home : Screen
    /** The saved places list. */
    data object Locations : Screen
    /** City search. */
    data object Search : Screen
    /** The first-run welcome screen. */
    data object Welcome : Screen
    /** Day details for one place, starting on day [index]. */
    data class Day(val placeId: String, val index: Int) : Screen
    /** The radar map, centred on a place. */
    data class Radar(val placeId: String) : Screen
    /** The full text of a place's weather alerts. */
    data class Alerts(val placeId: String) : Screen
    /** The moon view for a place (opened from the Moon card). */
    data class Moon(val placeId: String) : Screen
    /** A tile's full detail page for a place. */
    data class Detail(val placeId: String, val kind: io.github.lionblaze55.aquilo.ui.Detail) : Screen
}

/** Writes a screen as text, so the open screens can be restored after the phone is turned. */
internal fun Screen.save(): String = when (this) {
    Screen.Home -> "home"
    Screen.Locations -> "locations"
    Screen.Search -> "search"
    Screen.Welcome -> "welcome"
    is Screen.Day -> "day|$index|$placeId"
    is Screen.Radar -> "radar||$placeId"
    is Screen.Alerts -> "alerts||$placeId"
    is Screen.Moon -> "moon||$placeId"
    is Screen.Detail -> "detail|${kind.name}|$placeId"
}

/** Reads a screen written by [save]. Anything unknown is the home screen. */
internal fun restoreScreen(s: String): Screen {
    val p = s.split("|", limit = 3)
    val id = p.getOrElse(2) { "" }
    return when (p[0]) {
        "locations" -> Screen.Locations
        "search" -> Screen.Search
        "welcome" -> Screen.Welcome
        "day" -> Screen.Day(id, p[1].toIntOrNull() ?: 0)
        "radar" -> Screen.Radar(id)
        "alerts" -> Screen.Alerts(id)
        "moon" -> Screen.Moon(id)
        "detail" -> io.github.lionblaze55.aquilo.ui.Detail.values().firstOrNull { it.name == p[1] }?.let { Screen.Detail(id, it) } ?: Screen.Home
        else -> Screen.Home
    }
}

/**
 * The app's only activity. Holds the screen stack, system bar styling and permission requests;
 * the screens are Compose (settings are a separate activity, see SettingsActivity).
 */
class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val openPlace = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // Only on a real launch. After a rotation Android hands over the same intent again, which
        // would jump back to the widget's place.
        if (savedInstanceState == null) handleIntent(intent)
        setContent { AquiloTheme { AppRoot(vm, openPlace) { lightContent -> setBars(lightContent) } } }
        // Hold the first frame until cached weather and its skies are ready (at most ~0.8 s), so the
        // app appears complete instead of assembling itself on screen.
        val content = findViewById<android.view.View>(android.R.id.content)
        val start = android.os.SystemClock.uptimeMillis()
        content.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val go = vm.ready.value || android.os.SystemClock.uptimeMillis() - start > 800
                if (go) content.viewTreeObserver.removeOnPreDrawListener(this)
                else content.postDelayed({ content.invalidate() }, 16)
                return go
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Opens the place a notification or widget pointed at. */
    private fun handleIntent(i: Intent?) {
        i?.getStringExtra(EXTRA_PLACE)?.let { openPlace.value = it }
    }

    /** White status and navigation bar icons over the sky, or automatic ones on list screens. */
    private fun setBars(onWeather: Boolean) {
        if (onWeather) enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        else enableEdgeToEdge(
            SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
    }

    companion object {
        const val EXTRA_PLACE = "place_id"
    }
}

/** Picks the screen from the top of the stack, with slide transitions between screens. */
@Composable
private fun AppRoot(vm: MainViewModel, openPlace: MutableStateFlow<String?>, setBars: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val stack = rememberSaveable(saver = listSaver({ l -> l.map { it.save() } }, { l -> l.map(::restoreScreen).toMutableStateList() })) {
        mutableStateListOf<Screen>(if (AquiloApp.settings.value.onboarded) Screen.Home else Screen.Welcome)
    }
    var forward by remember { mutableStateOf(true) }
    val places by vm.places.collectAsState()
    val weather by vm.weather.collectAsState()
    val settings by vm.settings.collectAsState()
    val pager = rememberPagerState { places.size.coerceAtLeast(1) }
    val scope = rememberCoroutineScope()

    /** Opens a screen on top of the current one. */
    fun push(s: Screen) {
        // A quick double tap would otherwise open the same page twice.
        if (stack.last() == s) return
        forward = true; stack.add(s)
    }
    /** Goes back one screen. */
    fun pop() { if (stack.size > 1) { forward = false; stack.removeAt(stack.lastIndex) } }
    /** Returns to the weather pages, optionally on [page]. */
    fun home(page: Int? = null) {
        forward = false
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        if (page != null) scope.launch { pager.scrollToPage(page.coerceAtMost((places.size - 1).coerceAtLeast(0))) }
    }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        vm.onLocationPermission(r.values.any { it })
    }
    /** Asks for location permission (or uses it if already granted). */
    fun requestLocation() {
        vm.updateSettings { it.copy(useCurrentLocation = true) }
        if (LocationHelper.hasPermission(ctx)) vm.refreshAll(true)
        else locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }

    var pendingNotif by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) pendingNotif?.invoke()
        pendingNotif = null
    }
    /** Asks for notification permission on Android 13+, then runs [then]. */
    fun requestNotifications(then: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingNotif = then
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else then()
    }

    /** Opens the settings activity, optionally on the About page or straight into an action. */
    fun openSettings(about: Boolean = false, action: String? = null) {
        ctx.startActivity(Intent(ctx, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_ABOUT, about)
            .apply { action?.let { putExtra(SettingsActivity.EXTRA_ACTION, it) } })
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        Backup.export(ctx, uri).fold(
            { Toast.makeText(ctx, "Settings and $it locations exported", Toast.LENGTH_SHORT).show() },
            { Toast.makeText(ctx, "Couldn't export: ${it.message}", Toast.LENGTH_LONG).show() },
        )
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        Backup.import(ctx, uri).fold(
            { Toast.makeText(ctx, "Settings restored" + if (it > 0) " with $it locations" else "", Toast.LENGTH_SHORT).show(); vm.refreshAll(false) },
            { Toast.makeText(ctx, "Couldn't import: ${it.message}", Toast.LENGTH_LONG).show() },
        )
    }

    // Welcome → location permission → home.
    val welcomeLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        vm.onLocationPermission(r.values.any { it })
        forward = true
        stack.clear(); stack.add(Screen.Home)
        if (r.values.none { it }) stack.add(Screen.Search)
    }

    // Refresh when coming back to the app.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_START && settings.onboarded) vm.refreshAll(false) }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    // Widget / notification taps open the matching location.
    val target by openPlace.collectAsState()
    LaunchedEffect(target, places) {
        val id = target ?: return@LaunchedEffect
        val i = places.indexOfFirst { it.id == id }
        if (i >= 0) { home(i); openPlace.value = null }
    }

    val screen = stack.last()
    LaunchedEffect(screen) {
        setBars(screen is Screen.Home || screen is Screen.Day || screen is Screen.Radar || screen is Screen.Welcome || screen is Screen.Moon || screen is Screen.Detail)
    }
    BackHandler(stack.size > 1) { pop() }

    val motion = io.github.lionblaze55.aquilo.ui.effectiveMotion(ctx, settings.motion)
    androidx.compose.runtime.CompositionLocalProvider(io.github.lionblaze55.aquilo.ui.LocalMotion provides motion) {
    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            val dir = if (forward) 1 else -1
            val ease = io.github.lionblaze55.aquilo.ui.EaseOutSmooth
            when (motion) {
                io.github.lionblaze55.aquilo.data.Motion.OFF -> androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                io.github.lionblaze55.aquilo.data.Motion.REDUCED -> fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                else -> (slideInHorizontally(tween(420, easing = ease)) { w -> dir * w / 5 } + fadeIn(tween(300, easing = ease)))
                    .togetherWith(slideOutHorizontally(tween(420, easing = ease)) { w -> -dir * w / 8 } + fadeOut(tween(220)))
            }
        },
        label = "nav",
    ) { s ->
        when (s) {
            Screen.Home -> HomeScreen(
                vm, pager,
                HomeActions(
                    openLocations = { push(Screen.Locations) },
                    openSettings = { openSettings() },
                    openSearch = { push(Screen.Search) },
                    openDay = { id, idx -> push(Screen.Day(id, idx)) },
                    openRadar = { id -> push(Screen.Radar(id)) },
                    openAlerts = { id -> push(Screen.Alerts(id)) },
                    openMoon = { id -> push(Screen.Moon(id)) },
                    openDetail = { id, kind -> push(Screen.Detail(id, kind)) },
                    openAbout = { openSettings(about = true) },
                    importSettings = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    exportSettings = { exportLauncher.launch("aquilo-settings.json") },
                ),
            )
            Screen.Locations -> LocationsScreen(vm, onBack = ::pop, onOpen = { home(it) }, onAdd = { push(Screen.Search) })
            Screen.Search -> SearchScreen(
                vm, onBack = ::pop,
                onPicked = { p -> home(); openPlace.value = p.id },
                onUseCurrent = { requestLocation(); home(0) },
            )
            Screen.Welcome -> WelcomeScreen(
                onContinue = {
                    if (LocationHelper.hasPermission(ctx)) { vm.onLocationPermission(true); forward = true; stack.clear(); stack.add(Screen.Home) }
                    else welcomeLocation.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                },
                onSearchInstead = {
                    vm.updateSettings { it.copy(onboarded = true, useCurrentLocation = false) }
                    forward = true; stack.clear(); stack.add(Screen.Home); stack.add(Screen.Search)
                },
            )
            is Screen.Day -> weather[s.placeId]?.let { DayDetailScreen(it, settings, s.index, onBack = ::pop) } ?: LaunchedEffect(Unit) { if (stack.last() == s) pop() }
            is Screen.Radar -> places.firstOrNull { it.id == s.placeId }?.let { RadarScreen(it, onBack = ::pop) } ?: LaunchedEffect(Unit) { if (stack.last() == s) pop() }
            is Screen.Alerts -> weather[s.placeId]?.let { AlertsScreen(it, onBack = ::pop) } ?: LaunchedEffect(Unit) { if (stack.last() == s) pop() }
            is Screen.Detail -> weather[s.placeId]?.let { io.github.lionblaze55.aquilo.ui.DetailScreen(it, settings, s.kind, onBack = ::pop) } ?: LaunchedEffect(Unit) { if (stack.last() == s) pop() }
            is Screen.Moon -> weather[s.placeId]?.let { io.github.lionblaze55.aquilo.ui.MoonScreen(it, settings, onBack = ::pop) } ?: LaunchedEffect(Unit) { if (stack.last() == s) pop() }
        }
    }
    // New version popup, checked when the app opens (see data/AppUpdater.kt).
    io.github.lionblaze55.aquilo.ui.UpdatePrompt(settings) { vm.updateSettings { it.copy(checkUpdates = false) } }
    }
}
