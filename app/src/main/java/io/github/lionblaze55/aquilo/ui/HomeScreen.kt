/*
 * The main screen: swipeable pages (one per place) over one shared animated sky, the left-aligned
 * header, cards, floating bottom bar, location pill when scrolled, drawer menu, and Moon mode:
 * the moon on its own clear sky (fading to the real sky as the weather scrolls up) and a single
 * fling that lands on the moon or on the weather.
 */
package io.github.lionblaze55.aquilo.ui

import kotlin.math.roundToInt
import androidx.compose.animation.core.animateTo
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import io.github.lionblaze55.aquilo.data.WeatherBundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.Sky
import io.github.lionblaze55.aquilo.data.Summary

/** What the home screen can ask the app to do: open screens, refresh, share and so on. */
data class HomeActions(
    val openLocations: () -> Unit,
    val openSettings: () -> Unit,
    val openSearch: () -> Unit,
    val openDay: (placeId: String, dayIndex: Int) -> Unit,
    val openRadar: (placeId: String) -> Unit,
    val openAlerts: (placeId: String) -> Unit,
    val openAbout: () -> Unit,
    val importSettings: () -> Unit = {},
    val exportSettings: () -> Unit = {},
    /** The moon view, from the Moon card (when Moon mode is off). */
    val openMoon: (placeId: String) -> Unit = {},
    /** A tile's full detail page (UV, wind, sunrise and sunset, air quality and so on). */
    val openDetail: (placeId: String, kind: Detail) -> Unit = { _, _ -> },
)

/** The home screen: a pager of places over the shared sky, the bottom bar and the side drawer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel, pager: PagerState, actions: HomeActions) {
    val places by vm.places.collectAsState()
    val weather by vm.weather.collectAsState()
    val settings by vm.settings.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val locating by vm.locating.collectAsState()
    val errors by vm.errors.collectAsState()
    val context = LocalContext.current

    if (places.isEmpty()) {
        EmptyHome(locating, actions)
        return
    }

    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }

    /** Shares the current place's weather as text. */
    fun share() {
        val place = places.getOrNull(pager.currentPage) ?: return
        val b = weather[place.id] ?: return
        val f = Fmt(settings)
        val d = b.todayDaily
        val text = "${b.place.name}: ${f.temp(b.current.temp)}, ${Conditions.describe(b.current.code, b.current.isDay)}" +
            (d?.let { ". High ${f.temp(it.tMax)}, low ${f.temp(it.tMin)}." } ?: ".") + "\n— via Aquilo (data: Open-Meteo.com)"
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share weather"))
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        scrimColor = Color.Black.copy(alpha = 0.45f),
        drawerContent = {
            AquiloDrawer(
                places = places, weather = weather, settings = settings, current = pager.currentPage,
                onSelect = { i -> scope.launch { drawer.close(); pager.animateScrollToPage(i) } },
                onAction = { a -> scope.launch { drawer.close() }; a() },
                actions = actions, onShare = ::share,
                onRadar = { places.getOrNull(pager.currentPage)?.let { actions.openRadar(it.id) } },
            )
        },
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF1F3A63))) {
            val progress = remember { androidx.compose.runtime.mutableStateMapOf<String, Float>() }
            // Moon mode: how much of the clear Moon mode sky each page shows (1 on the moon, 0 at the weather).
            val nightK = remember { androidx.compose.runtime.mutableStateMapOf<String, Float>() }
            var nightGlass by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
            val glass = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.graphics.ImageBitmap>() }
            var rootSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
            Box(Modifier.fillMaxSize().onSizeChanged { rootSize = it }) {
                SharedSky(places, weather, settings, pager, progress, nightK, { nightGlass = it }) { id, img -> if (img != null) glass[id] = img }
            }
            HorizontalPager(state = pager, beyondViewportPageCount = 1, key = { places.getOrNull(it)?.id ?: it }) { page ->
                val place = places.getOrNull(page) ?: return@HorizontalPager
                WeatherPage(
                    place = place,
                    bundle = weather[place.id],
                    settings = settings,
                    pageIndex = page,
                    pageCount = places.size,
                    isCurrentPage = pager.currentPage == page,
                    refreshing = place.id in refreshing,
                    error = errors[place.id],
                    onRefresh = { vm.refresh(place) },
                    actions = actions,
                    drawBackground = false,
                    onProgress = { progress[place.id] = it },
                    onNight = { nightK[place.id] = it },
                    nightGlass = nightGlass?.let { Glass(it, rootSize) },
                    glass = (glass[place.id] ?: weather[place.id]?.let { b ->
                        remember(b.fetchedAt) { b.skyArgs() }.let { a -> Landscape.cachedGlass(Conditions.sky(b.current.code), a.sunAlt, a.sunPos) }
                    })?.let { Glass(it, rootSize) },
                )
            }

            BottomBar(
                page = pager.currentPage, count = places.size, firstIsCurrent = places.firstOrNull()?.isCurrent == true,
                onList = { scope.launch { drawer.open() } }, onSearch = actions.openSearch,
                modifier = Modifier.align(Alignment.BottomCenter),
            )

        }
    }
}

/**
 * One sky behind all pages that cross-fades between locations as you swipe, instead of each
 * page dragging its own background along.
 */
@Composable
private fun SharedSky(
    places: List<Place>,
    weather: Map<String, WeatherBundle>,
    settings: AppSettings,
    pager: PagerState,
    progress: Map<String, Float>,
    nightK: Map<String, Float>,
    onNightGlass: (androidx.compose.ui.graphics.ImageBitmap?) -> Unit,
    onGlass: (String, androidx.compose.ui.graphics.ImageBitmap?) -> Unit = { _, _ -> },
) {
    if (places.isEmpty()) return
    val base by remember(places.size) {
        derivedStateOf { kotlin.math.floor(pager.currentPage + pager.currentPageOffsetFraction).toInt().coerceIn(0, places.lastIndex) }
    }
    // Moon mode: the moon (and the moon lore) sit on a clear sky with no sun or clouds, at the real
    // time of day (blue by day, starry at night). It fades out to the real weather sky as the
    // weather scrolls up.
    val night = if (settings.moonMode) remember(places) {
        derivedStateOf {
            val f = (pager.currentPage + pager.currentPageOffsetFraction - base).coerceIn(0f, 1f)
            val a = nightK[places[base].id] ?: 1f
            val b = places.getOrNull(base + 1)?.let { nightK[it.id] ?: 1f } ?: a
            a + (b - a) * f
        }
    } else null
    // While the night sky fully covers it, the real sky doesn't need to animate underneath.
    val covered by remember(night) { derivedStateOf { (night?.value ?: 0f) > 0.999f } }
    listOf(base, base + 1).filter { it in places.indices }.forEach { i ->
        val p = places[i]
        val b = weather[p.id]
        androidx.compose.runtime.key(p.id) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = if (i == base) 1f else (pager.currentPage + pager.currentPageOffsetFraction - base).coerceIn(0f, 1f)
            }) {
                // The incoming sky only animates while it's actually being swiped into view.
                val swiping by remember { derivedStateOf { pager.isScrollInProgress || pager.currentPageOffsetFraction != 0f } }
                val args = remember(b?.fetchedAt, System.currentTimeMillis() / 300_000) { b?.skyArgs() }
                WeatherBackground(
                    sky = b?.let { Conditions.sky(it.current.code) } ?: Sky.PARTLY,
                    night = b?.isNightNow ?: false,
                    golden = b?.let { isGolden(it) } ?: false,
                    animated = settings.animatedBackground && (i == base || swiping) && !covered,
                    dim = { progress[p.id] ?: 0f },
                    windKmh = b?.current?.windSpeed ?: 10.0,
                    windDir = b?.current?.windDir ?: 270,
                    precipRate = remember(b?.fetchedAt, System.currentTimeMillis() / 300_000) { b?.precipRateNow() },
                    sunAlt = args?.sunAlt, sunPos = args?.sunPos ?: 0.72f,
                    moonPhase = if (settings.moonMode) null else args?.moonPhase,
                    onGlass = { onGlass(p.id, it) },
                )
            }
        }
    }
    if (night != null) {
        val shown by remember(night) { derivedStateOf { night.value > 0.001f } }
        val b = weather[places[base].id]
        val args = remember(b?.fetchedAt, System.currentTimeMillis() / 300_000) { b?.skyArgs() }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = night.value }) {
            MoonSky(settings.animatedBackground && shown, args?.sunAlt ?: -18f, args?.sunPos ?: 0.72f, onNightGlass)
        }
    }
}

/** The Moon mode sky: clear, at the real time of day, with no sun or clouds behind the moon. */
@Composable
private fun MoonSky(animated: Boolean, sunAlt: Float, sunPos: Float, onGlass: (androidx.compose.ui.graphics.ImageBitmap?) -> Unit = {}) =
    WeatherBackground(Sky.CLEAR, night = sunAlt < -4f, golden = false, animated = animated, sunAlt = sunAlt, sunPos = sunPos,
        sunShown = { 0f }, clouds = false, onGlass = onGlass)

/** Floating bar at the bottom: locations on the left, page dots, search on the right. */
@Composable
private fun BottomBar(page: Int, count: Int, firstIsCurrent: Boolean, onList: () -> Unit, onSearch: () -> Unit, modifier: Modifier) {
    Box(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f))))
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .height(52.dp),
    ) {
        IconButton(onClick = onList, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(Icons.AutoMirrored.Filled.List, "Locations and menu", tint = Color.White)
        }
        if (count > 1) Box(Modifier.align(Alignment.Center)) { PageDots(page, count, firstIsCurrent) }
        IconButton(onClick = onSearch, modifier = Modifier.align(Alignment.CenterEnd)) {
            Icon(Icons.Filled.Search, "Search for a city", tint = Color.White)
        }
    }
}

/** The side drawer: places with their weather, and links to radar, settings and other screens. */
@Composable
internal fun AquiloDrawer(
    places: List<Place>,
    weather: Map<String, WeatherBundle>,
    settings: AppSettings,
    current: Int,
    onSelect: (Int) -> Unit,
    onAction: (() -> Unit) -> Unit,
    actions: HomeActions,
    onShare: () -> Unit,
    onRadar: () -> Unit,
) {
    val c = LocalListColors.current
    val f = remember(settings) { Fmt(settings) }
    ModalDrawerSheet(
        modifier = Modifier.width(318.dp),
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
        drawerContainerColor = c.background,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Aquilo", color = c.text, fontSize = 26.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                IconButton(onClick = { onAction(actions.openSettings) }) { Icon(Icons.Filled.Settings, "Settings", tint = c.text) }
            }
            Spacer(Modifier.height(14.dp))
            Text("Favourite locations", color = c.subText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 30.dp, bottom = 8.dp))
            ListGroup {
                places.forEachIndexed { i, p ->
                    val b = weather[p.id]
                    val sel = i == current
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(i) }
                            .background(if (sel) c.accent.copy(alpha = 0.1f) else Color.Transparent)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (b != null) WeatherIcon(Conditions.icon(b.current.code, !b.isNightNow), Modifier.size(32.dp))
                        else Spacer(Modifier.size(32.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(p.name, color = if (sel) c.accent else c.text, fontSize = 16.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                                if (p.isCurrent) Icon(Icons.Filled.LocationOn, "Current location", tint = c.subText, modifier = Modifier.padding(start = 3.dp).size(14.dp))
                            }
                            b?.todayDaily?.let { Text("${f.temp(it.tMax)} / ${f.temp(it.tMin)}", color = c.subText, fontSize = 13.sp) }
                        }
                        if (b != null) Text(f.temp(b.current.temp), color = c.text, fontSize = 20.sp)
                    }
                }
                if (places.isEmpty()) Text("No locations yet", color = c.subText, modifier = Modifier.padding(20.dp))
            }
            Spacer(Modifier.height(14.dp))
            ListGroup {
                DrawerRow(Icons.AutoMirrored.Filled.List, "Manage locations") { onAction(actions.openLocations) }
                DrawerRow(Icons.Filled.Add, "Add location") { onAction(actions.openSearch) }
                DrawerRow(Icons.Filled.Place, "Radar & satellite") { onAction(onRadar) }
                DrawerRow(Icons.Filled.Share, "Share weather") { onAction(onShare) }
            }
            Spacer(Modifier.height(14.dp))
            ListGroup {
                DrawerRow(Icons.Filled.KeyboardArrowDown, "Import settings") { onAction(actions.importSettings) }
                DrawerRow(Icons.Filled.KeyboardArrowUp, "Export settings") { onAction(actions.exportSettings) }
            }
            Spacer(Modifier.height(14.dp))
            ListGroup {
                DrawerRow(Icons.Filled.Settings, "Settings") { onAction(actions.openSettings) }
                DrawerRow(Icons.Filled.Info, "About Aquilo") { onAction(actions.openAbout) }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** One link row in the drawer. */
@Composable
private fun DrawerRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val c = LocalListColors.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.subText, modifier = Modifier.size(22.dp))
        Text(label, color = c.text, fontSize = 16.sp, modifier = Modifier.padding(start = 16.dp))
    }
}

/** First-run welcome screen. */
@Composable
fun WelcomeScreen(onContinue: () -> Unit, onSearchInstead: () -> Unit, animated: Boolean = LocalMotion.current == io.github.lionblaze55.aquilo.data.Motion.FULL) {
    Box(Modifier.fillMaxSize()) {
        WeatherBackground(Sky.PARTLY, night = false, golden = false, animated = animated)
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(104.dp).clip(RoundedCornerShape(30.dp)).background(Brush.verticalGradient(listOf(Color(0xFF2F7FE6), Color(0xFF66C3F5)))), contentAlignment = Alignment.Center) {
                WeatherIcon(io.github.lionblaze55.aquilo.data.IconKind.SUN_CLOUD, Modifier.size(80.dp))
            }
            Text("Aquilo", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Normal, modifier = Modifier.padding(top = 20.dp))
            Text("Forecasts, radar and alerts for the places you care about.", color = TextDim, fontSize = 16.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.weight(1f))
            WelcomePoint(Icons.Filled.LocationOn, "Your location is used to show the weather where you are. It's sent only as coordinates to the forecast service.")
            WelcomePoint(Icons.Filled.Info, "Weather data comes from open sources: Open-Meteo, the National Weather Service, RainViewer and NASA. No ads and no tracking.")
            Spacer(Modifier.height(24.dp))
            Text(
                "Continue", color = AccentBlue, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color.White).clickable(onClick = onContinue).padding(vertical = 15.dp),
            )
            Text(
                "Search for a city instead", color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(50)).clickable(onClick = onSearchInstead).padding(vertical = 12.dp),
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** One line on the welcome screen: an icon and a short sentence. */
@Composable
private fun WelcomePoint(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(text, color = TextDim, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 12.dp))
    }
}

/**
 * One place's page: the sky header (or the moon in Moon mode), then all the cards. A plain
 * scrolling column with every card built up front, so scrolling never has to compose anything.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeatherPage(
    place: Place,
    bundle: WeatherBundle?,
    settings: AppSettings,
    pageIndex: Int,
    pageCount: Int,
    isCurrentPage: Boolean,
    refreshing: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    actions: HomeActions,
    drawBackground: Boolean = true,
    onProgress: (Float) -> Unit = {},
    onNight: (Float) -> Unit = {},
    /** Frosted glass of the Moon mode sky, for the moon lover section cards. */
    nightGlass: Glass? = null,
    glass: Glass? = null,
) {
    val f = remember(settings) { Fmt(settings) }
    // The page is a plain scrolling Column, not a LazyColumn: it has only about ten cards, and
    // building them all up front (while the launch screen waits) means scrolling never has to
    // compose a card mid-gesture. That was the source of the small hitches as cards came into view.
    val scroll = rememberScrollState()
    val scrollScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenH = LocalConfiguration.current.screenHeightDp
    val headerDp = (screenH * 0.41f).dp
    val headerPx = with(density) { headerDp.toPx() }
    // Moon mode: the moon fills the whole window down to just above the bottom bar, so the slider
    // sits near the bottom of the screen with no empty band under it, and the moon gets the room.
    val ctxW = LocalContext.current
    val windowH: Int = remember(LocalConfiguration.current) {
        val act = ctxW as? android.app.Activity
        if (act != null && android.os.Build.VERSION.SDK_INT >= 30) act.windowManager.currentWindowMetrics.bounds.height()
        else ctxW.resources.displayMetrics.heightPixels
    }
    val navPx = androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(density)
    val heroPx = with(density) {
        // HAND-TUNING: space kept free for the bottom bar (52 dp + its 12 dp padding) plus a little air.
        (windowH - navPx - (64 + 6).dp.toPx()).takeIf { windowH > 0 && it > 300.dp.toPx() } ?: (screenH * 0.86f).dp.toPx()
    }
    val heroDp = with(density) { heroPx.toDp() }
    val gapPx = with(density) { 12.dp.toPx() }
    val moonMode = settings.moonMode
    val moonLover = moonMode && settings.moonLover
    // Night previewed on the moon timeline (0 = tonight); the moon lover sections follow it.
    var moonOffset by remember { mutableStateOf(0f) }
    /** Scroll position where the weather starts in Moon mode (just past the moon). */
    val heroStop = if (moonMode) heroPx + gapPx else 0f
    /** Where a fling from the moon lands: the start of the weather. */
    val moonStop = if (moonMode) heroPx + gapPx else 0f
    // How far the page has scrolled past its header (0..1). In Moon mode the moon comes first,
    // so this only starts once the moon has scrolled away.
    val progress by remember(moonMode, heroStop, headerPx) {
        derivedStateOf { ((scroll.value - heroStop) / (headerPx * 0.6f)).coerceIn(0f, 1f) }
    }
    // Moon mode: how far the moon has scrolled away (0..1).
    val heroGone by remember(heroPx) { derivedStateOf { (scroll.value / heroPx).coerceIn(0f, 1f) } }
    // Moon mode: the moon sits on the clear Moon mode sky (1), fading to the real sky (0) over
    // the second half of the moon's scroll, as the weather comes up.
    val nightK by remember(moonMode, heroStop) {
        derivedStateOf {
            if (!moonMode) 0f else {
                val start = heroPx * 0.35f
                1f - ((scroll.value - start) / (heroStop - start).coerceAtLeast(1f)).coerceIn(0f, 1f)
            }
        }
    }
    val motionNow = LocalMotion.current
    val defaultFling = androidx.compose.foundation.gestures.ScrollableDefaults.flingBehavior()
    // Moon mode: a fling that starts on the moon lands in one smooth motion, either back on the
    // moon or exactly at the start of the weather, never part-way and never with a second snap.
    val fling = remember(scroll, moonMode, moonStop, defaultFling, motionNow) {
        object : androidx.compose.foundation.gestures.FlingBehavior {
            override suspend fun androidx.compose.foundation.gestures.ScrollScope.performFling(initialVelocity: Float): Float {
                val v = scroll.value.toFloat()
                if (!moonMode || v >= moonStop - 1f) return with(defaultFling) { performFling(initialVelocity) }
                val toWeather = when {
                    initialVelocity > 400f -> true
                    initialVelocity < -400f -> false
                    else -> v > heroPx * 0.3f
                }
                val distance = if (toWeather) moonStop - v else -v
                if (kotlin.math.abs(distance) < 1f) return 0f
                if (motionNow == io.github.lionblaze55.aquilo.data.Motion.OFF) { scrollBy(distance); return 0f }
                var done = 0f
                androidx.compose.animation.core.AnimationState(0f, initialVelocity).animateTo(
                    distance,
                    androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 220f),
                ) {
                    val delta = value - done
                    val consumed = scrollBy(delta)
                    done += consumed
                    // Stop cleanly if the page can't move any further.
                    if (kotlin.math.abs(delta - consumed) > 0.5f) cancelAnimation()
                }
                return 0f
            }
        }
    }
    val sky = bundle?.let { Conditions.sky(it.current.code) } ?: Sky.PARTLY
    val night = bundle?.isNightNow ?: false
    val golden = bundle?.let { isGolden(it) } ?: false
    val is24h = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val pullState = rememberPullToRefreshState()

    var ownGlass by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var pageSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    @Suppress("NAME_SHADOWING") val glass = glass ?: ownGlass?.let { Glass(it, pageSize) }
    Box(Modifier.fillMaxSize().onSizeChanged { pageSize = it }) {
        val args = remember(bundle?.fetchedAt) { bundle?.skyArgs() }
        if (drawBackground) WeatherBackground(sky, night, golden, settings.animatedBackground && isCurrentPage, dim = { progress },
            windKmh = bundle?.current?.windSpeed ?: 10.0, windDir = bundle?.current?.windDir ?: 270,
            precipRate = remember(bundle?.fetchedAt) { bundle?.precipRateNow() },
            sunAlt = args?.sunAlt, sunPos = args?.sunPos ?: 0.72f, moonPhase = if (settings.moonMode) null else args?.moonPhase,
            onGlass = { ownGlass = it })
        var ownNightGlass by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
        if (drawBackground && moonMode) Box(Modifier.fillMaxSize().graphicsLayer { alpha = nightK }) {
            MoonSky(settings.animatedBackground && isCurrentPage, args?.sunAlt ?: -18f, args?.sunPos ?: 0.72f, onGlass = { ownNightGlass = it })
        }
        @Suppress("NAME_SHADOWING") val nightGlass = nightGlass ?: ownNightGlass?.let { Glass(it, pageSize) }
        val pageColors = remember(bundle?.fetchedAt, sky) { bundle?.palette()?.gradient ?: skyGradient(sky, night, golden) }
        LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { progress }.collect { onProgress(it) } }
        LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { nightK }.collect { onNight(it) } }

        PullToRefreshBox(
            isRefreshing = refreshing && isCurrentPage,
            onRefresh = onRefresh,
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState, isRefreshing = refreshing && isCurrentPage,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 48.dp),
                    containerColor = Color.White, color = AccentBlue,
                )
            },
        ) {
            if (bundle == null) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(place.name, color = Color.White, fontSize = 26.sp)
                    Spacer(Modifier.height(20.dp))
                    if (error != null) {
                        Text(error, color = TextDim, fontSize = 15.sp)
                        Spacer(Modifier.height(12.dp))
                        Text("Try again", color = Color.White, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f)).clickable(onClick = onRefresh).padding(horizontal = 22.dp, vertical = 10.dp))
                    } else CircularProgressIndicator(color = Color.White)
                }
                return@PullToRefreshBox
            }
            val navBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
            val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toFloat() }
            androidx.compose.runtime.CompositionLocalProvider(
                LocalCardFill provides (if (glass != null) glassTint(pageColors) else cardFillFor(pageColors)),
                LocalGlass provides glass,
            ) {
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(scroll, flingBehavior = fling)
                    .padding(start = 14.dp, end = 14.dp, bottom = navBottom + 76.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (moonMode) {
                    Box(Modifier.graphicsLayer {
                        // The moon lags behind the scroll, shrinks slightly and dissolves as the weather rises over it.
                        // Fade each draw directly rather than through an offscreen layer, which would clip the
                        // moon's soft glow into a hard-edged box at the sides.
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        val g = heroGone
                        val e = g * g * (3f - 2f * g)
                        alpha = (1f - e * 1.35f).coerceIn(0f, 1f)
                        translationY = scroll.value.toFloat().coerceAtMost(heroPx) * 0.45f
                        scaleX = 1f - 0.1f * e; scaleY = scaleX
                    }) {
                        // The lore sections are frosted against the Moon mode sky they sit on.
                        val moonColors = remember(args?.sunAlt?.roundToInt()) { skyPalette(Sky.CLEAR, (args?.sunAlt ?: -18f).roundToInt().toFloat()).gradient }
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalCardFill provides (if (nightGlass != null) glassTint(moonColors) else cardFillFor(moonColors)),
                            LocalGlass provides nightGlass,
                        ) { MoonHero(bundle, settings.distUnit, heroDp, moonOffset, { moonOffset = it }, lore = moonLover) }
                    }
                }
                Header(bundle, f, pageIndex, pageCount, if (moonMode) (screenH * 0.34f).dp else headerDp, error, is24h,
                    compact = moonMode, modifier = Modifier.graphicsLayer {
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        if (moonMode) {
                            // Rises into view as the moon leaves.
                            alpha = if (scroll.value < heroStop) (heroGone * 1.6f - 0.3f).coerceIn(0f, 1f) else 1f - progress * 0.9f
                        } else {
                            alpha = 1f - progress * 0.9f
                            translationY = scroll.value.toFloat().coerceAtMost(headerPx) * 0.35f
                        }
                    })
                if (settings.showAlerts && bundle.alerts.isNotEmpty()) AlertBanner(bundle, f, is24h) { actions.openAlerts(place.id) }
                HourlyCard(bundle, f, is24h)
                // Only add cards that have something to show, so there are no empty gaps.
                if (hasNowcast(bundle)) NowcastCard(bundle, f, is24h)
                DailyCard(bundle, f) { idx -> actions.openDay(place.id, idx) }
                DetailTiles(bundle, f) { actions.openDetail(place.id, it) }
                if (bundle.todayDaily != null) SunCard(bundle, is24h) { actions.openDetail(place.id, Detail.SUN) }
                if (bundle.air?.let { it.usAqi != null || it.euAqi != null } == true) AirQualityCard(bundle, settings) { actions.openDetail(place.id, Detail.AIR) }
                if (bundle.air?.pollen?.isNotEmpty() == true) PollenCard(bundle)
                // The Moon card opens the moon view; in Moon mode the moon is already at the top, so
                // tapping it glides you back up there instead.
                if (bundle.todayDaily != null) MoonCard(bundle, is24h) {
                    if (moonMode) scrollScope.launch {
                        if (motionNow == io.github.lionblaze55.aquilo.data.Motion.OFF) scroll.scrollTo(0)
                        else scroll.animateScrollTo(0, androidx.compose.animation.core.tween(750, easing = EaseOutSmooth))
                    } else actions.openMoon(place.id)
                }
                RadarCard { actions.openRadar(place.id) }
                Footer(bundle, is24h)
            }
            }
        }

        // A soft dark fade under the status bar, so cards slide away beneath it cleanly. (Cheaper than
        // masking the whole list through an off-screen buffer every frame.)
        val topFade = with(density) { WindowInsets.statusBars.getTop(this).toDp() } + 28.dp
        Box(Modifier.fillMaxWidth().height(topFade).graphicsLayer { alpha = (progress * 3f).coerceIn(0f, 1f) }
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.18f), Color.Transparent))))
        // Scrolled: the location name floats in a pill, top left.
        Text(
            place.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 14.dp, top = 6.dp).widthIn(max = 240.dp)
                .graphicsLayer {
                    val k = ((progress - 0.6f) / 0.3f).coerceIn(0f, 1f)
                    alpha = k; translationY = (1f - k) * -8.dp.toPx()
                }
                .clip(RoundedCornerShape(50)).background(Color(0xE62B2D31)).padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

/** Soft shadow behind large white text on the sky. */
val HeaderShadow = androidx.compose.ui.graphics.Shadow(Color(0x40000000), androidx.compose.ui.geometry.Offset(0f, 2f), 10f)

/** Whether the 15-minute nowcast shows rain in the next two hours (so the nowcast card is worth showing). */
fun hasNowcast(b: WeatherBundle): Boolean {
    val now = System.currentTimeMillis() / 1000
    val pts = b.minutely.filter { it.time >= now - 900 }.take(9)
    return pts.size >= 4 && pts.any { it.precip >= 0.05 }
}

/** Whether it's within 40 minutes of sunrise or sunset at this place (the golden-hour sky). */
fun isGolden(b: WeatherBundle): Boolean {
    val now = System.currentTimeMillis() / 1000
    val d = b.todayDaily?.takeIf { it.noSunTimes == null } ?: return false
    return kotlin.math.abs(now - d.sunrise) < 40 * 60 || kotlin.math.abs(now - d.sunset) < 40 * 60
}

/** The top of a page: place name, big temperature, conditions, high and low, and feels-like. */
@Composable
private fun Header(b: WeatherBundle, f: Fmt, page: Int, count: Int, height: androidx.compose.ui.unit.Dp, error: String?, is24h: Boolean, compact: Boolean = false, modifier: Modifier) {
    val c = b.current
    val today = b.todayDaily
    val shadow = androidx.compose.ui.text.TextStyle(shadow = HeaderShadow)
    Column(
        modifier.fillMaxWidth().height(height)
            .then(if (compact) Modifier.padding(top = 4.dp, bottom = 12.dp) else Modifier.statusBarsPadding().padding(top = 18.dp, bottom = 14.dp))
            .padding(start = 10.dp, end = 10.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (b.place.isCurrent) Icon(Icons.Filled.LocationOn, "Current location", tint = Color.White, modifier = Modifier.size(18.dp).padding(end = 2.dp))
            Text(b.place.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 300.dp), style = shadow)
        }
        Spacer(Modifier.weight(0.35f))
        // Capped so huge accessibility font sizes don't push the temperature off-screen.
        val bigTemp = (if (compact) 64f else 88f).let { (it / LocalDensity.current.fontScale * LocalDensity.current.fontScale.coerceAtMost(1.15f)).sp }
        Text(f.temp(c.temp), color = Color.White, fontSize = bigTemp, fontWeight = FontWeight.Light, lineHeight = bigTemp, style = shadow, maxLines = 1)
        Text(Conditions.describe(c.code, !b.isNightNow), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, style = shadow,
            modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(10.dp))
        if (today != null) Text("\u2191${f.temp(today.tMax)} / \u2193${f.temp(today.tMin)}", color = Color.White, fontSize = 15.sp, style = shadow)
        Text("Feels like ${f.temp(c.feelsLike)}", color = Color.White, fontSize = 15.sp, style = shadow, modifier = Modifier.padding(top = 2.dp))
        val now = remember(b.fetchedAt, System.currentTimeMillis() / 60_000) {
            java.time.ZonedDateTime.now(b.zone).format(java.time.format.DateTimeFormatter.ofPattern(if (is24h) "EEE, HH:mm" else "EEE, h:mm a", java.util.Locale.getDefault()))
        }
        Text(error ?: now, color = if (error != null) Color(0xFFFFD1D1) else Color.White, fontSize = 15.sp, style = shadow, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.weight(1f))
    }
}

/** The page dots in the bottom bar; the current-location page gets a small pin instead of a dot. */
@Composable
private fun PageDots(page: Int, count: Int, firstIsCurrent: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count.coerceAtMost(12)) { i ->
            val active = i == page
            if (i == 0 && firstIsCurrent) {
                Icon(Icons.Filled.LocationOn, null, tint = Color.White.copy(alpha = if (active) 1f else 0.45f), modifier = Modifier.size(10.dp).offset(y = (-0.5).dp))
            } else Dot(Color.White.copy(alpha = if (active) 1f else 0.45f), 6)
        }
    }
}

/** Shown when there are no places yet: a short welcome and ways to add one. */
@Composable
private fun EmptyHome(locating: Boolean, actions: HomeActions) {
    Box(Modifier.fillMaxSize()) {
        WeatherBackground(Sky.PARTLY, night = false, golden = false, animated = LocalMotion.current == io.github.lionblaze55.aquilo.data.Motion.FULL)
        Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            WeatherIcon(io.github.lionblaze55.aquilo.data.IconKind.SUN_CLOUD, Modifier.size(120.dp))
            Spacer(Modifier.height(16.dp))
            if (locating) {
                Text("Finding your location…", color = Color.White, fontSize = 20.sp)
                Spacer(Modifier.height(20.dp))
                CircularProgressIndicator(color = Color.White)
            } else {
                Text("Welcome to Aquilo", color = Color.White, fontSize = 26.sp)
                Text("Add a location to see the weather.", color = TextDim, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(28.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable(onClick = actions.openSearch).padding(horizontal = 26.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, null, tint = AccentBlue, modifier = Modifier.size(20.dp))
                    Text("Search for a city", color = AccentBlue, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        Row(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(4.dp)) {
            IconButton(onClick = actions.openSearch) { Icon(Icons.Filled.Add, "Add location", tint = Color.White) }
            IconButton(onClick = actions.openSettings) { Icon(Icons.Filled.MoreVert, "Settings", tint = Color.White) }
        }
    }
}

/** Fades its content in and out with [visible]. */
@Composable
fun FadeIn(visible: Boolean, content: @Composable () -> Unit) =
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) { content() }

