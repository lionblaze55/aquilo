/*
 * The weather values that have a tile on the main page and a page of their own.
 *
 * To add one: copy a small file from this folder (HumidityTile.kt is a good start), change it, and
 * add a line to [TileKind] below. The grid, the page and the tests pick it up by themselves.
 */
package io.github.lionblaze55.aquilo.ui.tiles

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import io.github.lionblaze55.aquilo.data.AppSettings
import io.github.lionblaze55.aquilo.data.Clock
import io.github.lionblaze55.aquilo.data.DailyPoint
import io.github.lionblaze55.aquilo.data.Fmt
import io.github.lionblaze55.aquilo.data.HourlyPoint
import io.github.lionblaze55.aquilo.data.Summary
import io.github.lionblaze55.aquilo.data.WeatherBundle
import java.util.Locale

/** Every tile, in the order the main page shows them. The names are saved, so don't rename them. */
enum class TileKind(val title: String, internal val info: TileInfo) {
    UV("UV index", UvTile),
    HUMIDITY("Humidity", HumidityTile),
    WIND("Wind", WindTile),
    FEELS("Feels like", FeelsLikeTile),
    PRESSURE("Pressure", PressureTile),
    VISIBILITY("Visibility", VisibilityTile),
    PRECIP("Precipitation", PrecipitationTile),
    SUNSHINE("Sunshine", SunshineTile),
    // These two have a big card of their own on the main page instead of a tile.
    SUN("Sunrise & sunset", SunTile),
    AIR("Air quality", AirTile);

    /** The title as part of a sentence. */
    internal val inWords: String get() = if (this == UV) "the UV index" else title.lowercase(Locale.getDefault()).replace("&", "and")
}

/** What one tile shows, on the main page and on its own page. */
internal interface TileInfo {
    /** False for values with a card of their own, which aren't in the grid. */
    val inGrid: Boolean get() = true

    /** The title in the grid. Only needed if it depends on the weather. */
    fun gridTitle(b: WeatherBundle): String? = null

    /** The inside of the tile in the grid. */
    @Composable
    fun ColumnScope.GridTile(b: WeatherBundle, f: Fmt) {}

    /** The "About" text at the bottom of the page. */
    val about: String

    /**
     * Whether an hour has this value. The forecast leaves gaps, mostly in visibility, pressure and
     * humidity, and those hours are left out so they don't show as fog or a 0% reading.
     */
    fun hasValue(h: HourlyPoint): Boolean = !h.temp.isNaN()

    /** Whether there's enough data for a page. */
    fun hasPage(today: Today): Boolean = today.hours.size >= 12

    /** The chart, the big number and the words for today. */
    fun page(today: Today): Page

    /** Extra cards on the page, such as a scale or a compass. [at] is the chosen point in the chart. */
    @Composable
    fun Extras(today: Today, page: Page, at: Int) {}
}

/** Today at one place: everything a page needs to know. */
internal class Today(val bundle: WeatherBundle, val settings: AppSettings, val daily: DailyPoint, val hours: List<HourlyPoint>,
    val start: Long, val is24h: Boolean) {
    val format = Fmt(settings)
    val times = hours.map { it.time }

    /** The hour at point [i] in the chart. */
    fun hour(i: Int) = hours[i.coerceIn(0, hours.lastIndex)]
    /** A clock time in the place's own time zone. */
    fun clock(epoch: Long) = Summary.timeLabel(bundle, epoch, is24h)
}

/**
 * What a page shows. [value] and [unit] are the big number and [sub] the line under it, all for a
 * point in the chart. [summary] describes the whole day in a sentence or two.
 */
internal class Page(
    val series: Series,
    val value: (Int) -> String,
    val unit: (Int) -> String? = { null },
    val sub: (Int) -> String,
    val summary: String,
)

/** Today as [kind]'s page sees it, or null if the forecast doesn't have enough of its values. */
internal fun todayFor(kind: TileKind, b: WeatherBundle, s: AppSettings, is24h: Boolean): Today? {
    val d = b.todayDaily ?: return null
    val start = d.date.atStartOfDay(b.zone).toEpochSecond()
    val now = Clock.nowSec()
    val hours = b.hourly.filter { it.time >= start && it.time < start + 86400 }
        .map { if (now >= it.time && now < it.time + 3600) withCurrent(it, b) else it }
        .filter { kind.info.hasValue(it) }
    return Today(b, s, d, hours, start, is24h).takeIf { kind.info.hasPage(it) }
}

/**
 * The hour that's under way, with the conditions reported for right now in place of the hourly
 * forecast, so "Now" on a page says the same as the tile that opened it.
 */
private fun withCurrent(h: HourlyPoint, b: WeatherBundle): HourlyPoint {
    val c = b.current
    /** The reported value, or the hour's own when the report is missing. */
    fun pick(now: Double, hour: Double) = if (now.isNaN()) hour else now
    return h.copy(
        temp = pick(c.temp, h.temp), feelsLike = pick(c.feelsLike, h.feelsLike),
        humidity = if (c.humidity > 0) c.humidity else h.humidity, dewPoint = pick(c.dewPoint, h.dewPoint),
        cloudCover = c.cloudCover, visibility = pick(c.visibility, h.visibility), pressure = pick(c.pressure, h.pressure),
        windSpeed = pick(c.windSpeed, h.windSpeed), windDir = c.windDir, windGust = pick(c.windGust, h.windGust), uv = pick(c.uv, h.uv),
    )
}
