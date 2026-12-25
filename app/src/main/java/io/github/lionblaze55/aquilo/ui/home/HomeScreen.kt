/*
 * The main screen: swipe between places over one shared sky.
 *
 *   WeatherPage.kt  one place: the header and all the cards
 *   PageScroll.kt   what scrolling does to the header, the moon and the sky
 *   SharedSky.kt    the sky behind the pages
 *   Drawer.kt       the menu
 *   Welcome.kt      what shows before there's any weather
 */
package io.github.lionblaze55.aquilo.ui.home

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Conditions
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.settings.action
import io.github.lionblaze55.aquilo.ui.Dot
import io.github.lionblaze55.aquilo.ui.Glass
import io.github.lionblaze55.aquilo.ui.MainViewModel
import io.github.lionblaze55.aquilo.ui.sky.Landscape
import io.github.lionblaze55.aquilo.ui.sky.skyArgs
import io.github.lionblaze55.aquilo.ui.tiles.TileKind
import kotlinx.coroutines.launch

/** What the home screen can ask the app to do. */
data class HomeActions(
    val openLocations: () -> Unit,
    val openSettings: () -> Unit,
    val openAbout: () -> Unit,
    val openSearch: () -> Unit,
    val openDay: (placeId: String, dayIndex: Int) -> Unit,
    val openRadar: (placeId: String) -> Unit,
    val openAlerts: (placeId: String) -> Unit,
    /** The moon view, from the Moon card. */
    val openMoon: (placeId: String) -> Unit,
    /** A tile's page. */
    val openTile: (placeId: String, kind: TileKind) -> Unit,
    val importSettings: () -> Unit,
    val exportSettings: () -> Unit,
)

/** The home screen: a page for every place over one shared sky, the bottom bar and the drawer. */
@Composable
fun HomeScreen(vm: MainViewModel, pager: PagerState, actions: HomeActions) {
    val places by vm.places.collectAsState()
    val weather by vm.weather.collectAsState()
    val settings by vm.settings.collectAsState()
    val locating by vm.locating.collectAsState()
    if (places.isEmpty()) { EmptyHome(locating, actions); return }

    val context = LocalContext.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    val current = places.getOrNull(pager.currentPage)

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        scrimColor = Color.Black.copy(alpha = 0.45f),
        drawerContent = {
            Drawer(
                places, weather, settings, pager.currentPage, actions,
                onSelect = { i -> scope.launch { drawer.close(); pager.animateScrollToPage(i) } },
                onAction = { action -> scope.launch { drawer.close() }; action() },
                onShare = { weather[current?.id]?.let { shareWeather(context, it, settings) } },
                onRadar = { current?.let { actions.openRadar(it.id) } },
            )
        },
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF1F3A63))) {
            val skies = remember { SkyLinks() }
            SharedSky(places, weather, settings, pager, skies)
            HorizontalPager(state = pager, beyondViewportPageCount = 1, key = { places.getOrNull(it)?.id ?: it }) { page ->
                places.getOrNull(page)?.let { place -> PlacePage(vm, place, weather[place.id], settings, skies, pager.currentPage == page, actions) }
            }
            BottomBar(
                page = pager.currentPage, count = places.size, firstIsCurrent = places.first().isCurrent,
                onList = { scope.launch { drawer.open() } }, onSearch = actions.openSearch,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** One place's page, connected to the sky behind it. */
@Composable
private fun PlacePage(vm: MainViewModel, place: Place, b: WeatherBundle?, settings: AppSettings, skies: SkyLinks, isCurrent: Boolean,
    actions: HomeActions) {
    val refreshing by vm.refreshing.collectAsState()
    val errors by vm.errors.collectAsState()
    // Until the sky has drawn itself, use its picture from last time so cards don't change colour.
    val glass = skies.glass[place.id] ?: b?.let {
        val args = remember(it.fetchedAt) { it.skyArgs() }
        Landscape.cachedGlass(Conditions.sky(it.current.code), args.sunAlt, args.sunPos)
    }
    WeatherPage(
        place, b, settings, actions,
        refreshing = isCurrent && place.id in refreshing,
        error = errors[place.id],
        onRefresh = { vm.refresh(place) },
        glass = glass?.let { Glass(it, skies.size) },
        moonGlass = skies.moonGlass?.let { Glass(it, skies.size) },
        onScrolled = { skies.scrolled[place.id] = it },
        onMoonSky = { skies.moonSky[place.id] = it },
    )
}

/** Shares a place's weather as text. */
private fun shareWeather(ctx: Context, b: WeatherBundle, settings: AppSettings) {
    val f = Fmt(settings)
    val now = "${b.place.name}: ${f.temp(b.current.temp)}, ${Conditions.describe(b.current.code, b.current.isDay)}."
    val today = b.todayDaily?.let { " High ${f.temp(it.tMax)}, low ${f.temp(it.tMin)}." }.orEmpty()
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "$now$today\n— via Aquilo (data: Open-Meteo.com)")
    ctx.startActivity(Intent.createChooser(send, "Share weather"))
}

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

/** The page dots in the bottom bar; the current-location page gets a small pin instead of a dot. */
@Composable
private fun PageDots(page: Int, count: Int, firstIsCurrent: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count.coerceAtMost(12)) { i ->
            val active = i == page
            if (i == 0 && firstIsCurrent) {
                Icon(Icons.Filled.LocationOn, null, tint = Color.White.copy(alpha = if (active) 1f else 0.45f),
                    modifier = Modifier.size(10.dp).offset(y = (-0.5).dp))
            } else Dot(Color.White.copy(alpha = if (active) 1f else 0.45f), 6)
        }
    }
}
