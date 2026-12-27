/*
 * One place's page on the main screen. The list of cards is in PageContent().
 */
package io.github.lionblaze55.aquilo.ui.home

import android.text.format.DateFormat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.Motion
import io.github.lionblaze55.aquilo.data.Place
import io.github.lionblaze55.aquilo.data.Sky
import io.github.lionblaze55.aquilo.data.WeatherBundle
import io.github.lionblaze55.aquilo.ui.AccentBlue
import io.github.lionblaze55.aquilo.ui.EaseOutSmooth
import io.github.lionblaze55.aquilo.ui.FrostedCards
import io.github.lionblaze55.aquilo.ui.Glass
import io.github.lionblaze55.aquilo.ui.LocalMotion
import io.github.lionblaze55.aquilo.ui.TextDim
import io.github.lionblaze55.aquilo.ui.cards.AirQualityCard
import io.github.lionblaze55.aquilo.ui.cards.AlertBanner
import io.github.lionblaze55.aquilo.ui.cards.DailyCard
import io.github.lionblaze55.aquilo.ui.cards.Footer
import io.github.lionblaze55.aquilo.ui.cards.HourlyCard
import io.github.lionblaze55.aquilo.ui.cards.MoonCard
import io.github.lionblaze55.aquilo.ui.cards.NowcastCard
import io.github.lionblaze55.aquilo.ui.cards.PollenCard
import io.github.lionblaze55.aquilo.ui.cards.RadarCard
import io.github.lionblaze55.aquilo.ui.cards.SunCard
import io.github.lionblaze55.aquilo.ui.cards.hasAirQuality
import io.github.lionblaze55.aquilo.ui.cards.hasNowcast
import io.github.lionblaze55.aquilo.ui.moon.MoonHero
import io.github.lionblaze55.aquilo.ui.sky.palette
import io.github.lionblaze55.aquilo.ui.sky.skyArgs
import io.github.lionblaze55.aquilo.ui.sky.skyPalette
import io.github.lionblaze55.aquilo.ui.tiles.TileGrid
import io.github.lionblaze55.aquilo.ui.tiles.TileKind
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * One place's page: the header, or the moon in Moon mode, then all the cards. The sky behind it
 * is drawn by [SharedSky]; [onScrolled] and [onMoonSky] tell it how far the page has scrolled.
 *
 * [glass] is a blurred copy of that sky for the frosted cards and [moonGlass] one of Moon mode's sky.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeatherPage(
    place: Place, b: WeatherBundle?, settings: AppSettings, actions: HomeActions,
    refreshing: Boolean, error: String?, onRefresh: () -> Unit,
    glass: Glass?, moonGlass: Glass?,
    onScrolled: (Float) -> Unit = {}, onMoonSky: (Float) -> Unit = {},
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val scroll = rememberPageScroll(settings.moonMode, (screenHeight * 0.41f).dp)
    // Tells the sky right away, so it's correct in the first frame when the page opens scrolled down.
    DisposableEffect(scroll) { onScrolled(scroll.pastHeader); onMoonSky(scroll.moonSky); onDispose { } }
    LaunchedEffect(scroll) { snapshotFlow { scroll.pastHeader }.collect { onScrolled(it) } }
    LaunchedEffect(scroll) { snapshotFlow { scroll.moonSky }.collect { onMoonSky(it) } }

    Box(Modifier.fillMaxSize()) {
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing, onRefresh = onRefresh, state = pull,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pull, isRefreshing = refreshing, containerColor = Color.White, color = AccentBlue,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 48.dp),
                )
            },
        ) {
            if (b == null) Waiting(place, error, onRefresh)
            else {
                val sky = remember(b.fetchedAt) { b.palette().gradient }
                FrostedCards(glass, sky) { PageContent(b, settings, actions, scroll, moonGlass, error) }
            }
        }
        TopFade { scroll.pastHeader }
        NamePill(place.name, Modifier.align(Alignment.TopStart)) { scroll.pastHeader }
    }
}

/** Everything on the page, top to bottom. To move, remove or add a card, do it here. */
@Composable
private fun PageContent(b: WeatherBundle, settings: AppSettings, actions: HomeActions, scroll: PageScroll, moonGlass: Glass?, error: String?) {
    val f = remember(settings) { Fmt(settings) }
    val is24h = DateFormat.is24HourFormat(LocalContext.current)
    val id = b.place.id
    val scope = rememberCoroutineScope()
    val motion = LocalMotion.current
    // A plain column, not a lazy one. There are only about ten cards, and having them all ready
    // means scrolling never has to build one, which used to cause small hitches.
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll.state, flingBehavior = rememberPageFling(scroll))
            .padding(start = 14.dp, end = 14.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 76.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (settings.moonMode) Moon(b, settings, scroll, moonGlass)
        PageHeader(b, f, is24h, error, compact = settings.moonMode, Modifier.graphicsLayer { with(scroll) { moveHeader() } })
        if (settings.showAlerts && b.alerts.isNotEmpty()) AlertBanner(b, is24h) { actions.openAlerts(id) }
        HourlyCard(b, f, is24h)
        if (hasNowcast(b)) NowcastCard(b, f, is24h)
        DailyCard(b, f) { day -> actions.openDay(id, day) }
        TileGrid(b, f) { actions.openTile(id, it) }
        if (b.todayDaily != null) SunCard(b, is24h) { actions.openTile(id, TileKind.SUN) }
        if (hasAirQuality(b)) AirQualityCard(b, settings) { actions.openTile(id, TileKind.AIR) }
        if (b.air?.pollen?.isNotEmpty() == true) PollenCard(b)
        if (b.todayDaily != null) MoonCard(b, is24h) {
            if (!settings.moonMode) actions.openMoon(id)
            // In Moon mode the moon is already at the top, so glide back up to it.
            else scope.launch { if (motion == Motion.OFF) scroll.state.scrollTo(0) else scroll.state.animateScrollTo(0,
                tween(750, easing = EaseOutSmooth)) }
        }
        RadarCard { actions.openRadar(id) }
        Footer(b, is24h)
    }
}

/** Moon mode: the big moon at the top of the page. Its cards are frosted against the moon's own sky. */
@Composable
private fun Moon(b: WeatherBundle, settings: AppSettings, scroll: PageScroll, glass: Glass?) {
    // The night picked on the timeline, in days from tonight.
    var night by rememberSaveable { mutableFloatStateOf(0f) }
    val sunAlt = remember(b.fetchedAt) { b.skyArgs().sunAlt.roundToInt().toFloat() }
    val sky = remember(sunAlt) { skyPalette(Sky.CLEAR, sunAlt).gradient }
    Box(Modifier.graphicsLayer { with(scroll) { moveMoon() } }) {
        FrostedCards(glass, sky) {
            MoonHero(b, settings.distUnit, with(LocalDensity.current) { scroll.moonHeight.toDp() }, night, { night = it }, lore = settings.moonLover)
        }
    }
}

/** What a page shows before its forecast arrives: a spinner, or the error and a button. */
@Composable
private fun Waiting(place: Place, error: String?, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(place.name, color = Color.White, fontSize = 26.sp)
        Spacer(Modifier.height(20.dp))
        if (error == null) { CircularProgressIndicator(color = Color.White); return@Column }
        Text(error, color = TextDim, fontSize = 15.sp)
        Spacer(Modifier.height(12.dp))
        Text("Try again", color = Color.White, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f)).clickable(onClick = onRetry)
                .padding(horizontal = 22.dp, vertical = 10.dp))
    }
}

/** A soft dark fade under the status bar once the page has scrolled, so cards slide away beneath it. */
@Composable
private fun TopFade(scrolled: () -> Float) {
    val height = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 28.dp
    Box(Modifier.fillMaxWidth().height(height).graphicsLayer { alpha = (scrolled() * 3f).coerceIn(0f, 1f) }
        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.18f), Color.Transparent))))
}

/** The place's name in the top left corner, once the header has scrolled away. */
@Composable
private fun NamePill(name: String, modifier: Modifier, scrolled: () -> Float) {
    Text(
        name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.statusBarsPadding().padding(start = 14.dp, top = 6.dp).widthIn(max = 240.dp)
            .graphicsLayer {
                val shown = ((scrolled() - 0.6f) / 0.3f).coerceIn(0f, 1f)
                alpha = shown; translationY = (1f - shown) * -8.dp.toPx()
            }
            .clip(RoundedCornerShape(50)).background(Color(0xE62B2D31)).padding(horizontal = 18.dp, vertical = 10.dp),
    )
}
