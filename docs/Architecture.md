# Architecture

One activity (`MainActivity`) with Jetpack Compose screens, a native settings activity, Glance
widgets and WorkManager jobs. Code lives in `app/src/main/java/io/github/lionblaze55/aquilo/`.

```
data/      what the weather is      (network, parsing, caching, settings, astronomy)
ui/        what you see             (screens, cards, sky, moon, icons, theme)
widget/    home-screen widgets      (Glance)
work/      background jobs          (refresh, notifications, Gadgetbridge)
```

## Flow

1. **Settings and places** are stored in SharedPreferences (`data/Stores.kt`) and exposed as
   `StateFlow`s. `AquiloApp` holds the single instances.
2. **Weather** is fetched per place by `WeatherRepository` (`data/Repository.kt`), which also keeps
   the last response on disk so the app opens instantly.
3. **`MainViewModel`** loads those cached forecasts off the main thread, paints the first skies,
   then sets `ready`. `MainActivity` holds its first frame until then (max 0.8 s), so the app
   appears complete instead of assembling on screen.
4. **Screens** (`ui/`) read the view-model's flows. `AppRoot` in `MainActivity.kt` switches
   between Home, Locations, Search, Day, Detail, Radar, Alerts and Moon with motion-aware transitions.
5. **Background work** (`work/Work.kt`) refreshes on a schedule, then updates notifications,
   widgets and Gadgetbridge.

## Main screen structure (`ui/HomeScreen.kt`)

```
HomeScreen
├─ SharedSky                one animated sky behind all pages; cross-fades while you swipe
│                           (plus Moon mode's clear sky, faded by nightK)
├─ HorizontalPager          one WeatherPage per place
│   └─ WeatherPage
│       ├─ Column (scroll)  [MoonHero] · Header · alert · hourly · nowcast · 10-day · tiles · …
│       ├─ [MoonSky]        Moon mode's clear sky over the real one while the moon shows
│       ├─ top fade         dark gradient under the status bar
│       └─ location pill    appears once you scroll past the header
├─ BottomBar                locations/menu · page dots · search
└─ AquiloDrawer             locations, radar, share, import/export, settings
```

Each card is a `GlassCard` (`ui/Components.kt`). It shows the blurred sky behind it, which it
gets through `LocalGlass`.

## Today: full-day numbers, forward-looking words

Like most phone weather apps, today's high, low and icons are the whole calendar day's, everywhere
they're shown: the header, the 10-day forecast, the day details, widgets, notifications and
Gadgetbridge. Words that talk about the day look only ahead, so nothing describes weather that
already happened. `WeatherBundle.todayAhead()` (`data/Models.kt`) rebuilds today from the current
conditions and the hourly forecast between now and midnight, and it's used for:

- the summary under Hourly (`Summary.headline`): "High of 50° later today" only while the high is
  still to come, otherwise "Falling to 38° tonight" (from `tonightLow()`);
- the morning notification's sentence (`Summary.dailyLine`);
- the UV tile, which mentions a peak only if it's still ahead;
- today's chance of rain or snow in the 10-day forecast (`forecastDays`).

## Detail pages (`ui/DetailPages.kt`)

Tapping a tile (UV, humidity, wind, feels like, pressure, visibility, precipitation, sunshine) or
the Sunrise & sunset or Air quality card opens its own page for today. Other days are summed up
in the 10-day forecast and the day details. All pages share one frame in `DetailScreen`:

1. a big readout for the chosen time;
2. a chart of today you can drag or tap, with a slider under it. Both only react to sideways
   drags, so they never catch a page scroll;
3. a sentence or two about the day;
4. extras for that page (`Extras`): the UV and dew point scales, a compass and Beaufort force,
   a pressure gauge, sun times with twilight and golden hour, pollutants and pollen;
5. an About card in plain words (`about()`).

Each page is a `Page` built by `buildPage()`: the chart's `Series` plus the readout and summary
text. To add a page, add a `Detail` entry and a branch in `buildPage()` and `about()`, and
optionally `Extras()`. `hasValue()` says which hours have the page's value: gaps in the forecast
(null in the response) are left out. The hour under way uses the reported current conditions
(`withCurrent()`), so "Now" matches the tile. The sun page charts the sun's height every 10
minutes from `Astronomy.sunAltitude`, and gets its direction and twilight times from
`sunAzimuth`, `sunCrossing` and `solarNoon` (`data/Astronomy.kt`).

## Refreshing (`MainViewModel`, `data/Repository.kt`)

A refresh shows the forecast the moment it arrives. Nothing else may hold it up:

- **Location** can take 12 seconds indoors. `relocate()` looks for it on the side and fetches again
  only if the phone has moved. The last known place refreshes straight away.
- **Air quality, alerts and missing visibility** are requested at the same time as the forecast.
  `refresh()` hands over the forecast early through `onForecast`, with the last known values for
  whatever is still on its way, and returns the finished bundle after.
- **Other cities** refresh side by side. `refreshing` holds the ids still waiting for a forecast,
  so each page has its own spinner.

`RefreshSpeedTest` checks all of this with slow and failing services (`Api.fakeNet`).

## Background work (`work/Work.kt`)

`Scheduler.apply()` runs every time the app's process starts, and Android often starts the process
just to run a job. So it must never cancel a job that's waiting to run. The daily notification is
kept as it is (`KEEP`) unless its settings changed, and `DailyWorker` books the next day's run for
the exact hour.

If the air quality or alerts request fails, `WeatherRepository` keeps the last response (12 hours
for air quality, 24 for alerts) so a warning doesn't vanish because of a bad connection.

A new setting has to be added to `SettingsStore.KEYS` as well as `load()` and `update()`. The
settings screen reads the saved file, so a setting that was never saved would show as off.

## Radar and satellite map (`ui/RadarScreen.kt`, `ui/MapTiles.kt`)

osmdroid handles the gestures and the marker. Aquilo loads and draws the tiles itself:

- `TileSource` is one set of tiles (a radar frame, a satellite, the base map) and `TileLayer` draws
  one or more of them. For satellites `sourcesFor()` picks the one closest to each tile.
- `tileWants()` lists the tiles worth having for the current view, most important first: a rough
  picture, what's on screen, a ring around it, then the other radar frames.
- `TileStore` has 6 workers that take tiles from that list. A new list replaces the old one, so
  tiles you've moved away from are never started. Failed tiles are tried again after a growing
  pause, and a 429 or 503 pauses everything for as long as the server asks.
- `TileOverlay` draws what's loaded. A missing tile is filled in from a rougher or sharper one.

Every arriving tile calls `postInvalidate()`. osmdroid's own `TilesOverlay` doesn't do that for
extra layers, which is why tiles used to stay hidden until the map was touched.

`RadarTest` runs the whole screen against a fake server that is slow, drops requests and refuses
some. `MapNet` is where it plugs in.

## Moon mode

When it's on, each page starts with `MoonHero` (`ui/MoonHero.kt`). It's as tall as the window
minus the navigation bar and the bottom bar (`heroPx` in `WeatherPage`), so the slider sits near
the bottom of the screen and the moon (up to 360 dp) takes the rest. The night picked on the
timeline (`moonOffset`) is held by `WeatherPage`. Behind the moon is Moon mode's own clear sky
(`MoonSky`, see [Rendering](Rendering.md#moon-modes-sky-moonsky-uihomescreenkt)).

With Moon mode off, tapping the Moon card opens `MoonScreen` (`Screen.Moon`): the same `MoonHero`
filling one screen that doesn't scroll.

With **Moon lover** on, `MoonHero(lore = true)` adds a frosted bar between the stats and the
timeline (`LoreChips`), in both places. It's split into four equal sections (Moon, Energy, Sign,
Wheel), each with a symbol and chevron above its headline. Font scaling is capped at 115% inside
the bar so it keeps its height with large system fonts. The text comes from `data/MoonLore.kt`.

Tapping a section opens its details in a panel (`LoreSheet`) that slides up over the moon and its
stats from just above the bar, leaving the bar and the timeline uncovered. The open section is lit
and its chevron flips. Tapping it again, or the moon around the panel, closes it. The panel
overlays the moon instead of taking space, so the moon area keeps its height and the page scrolls
the same whether a section is open or not. Long sections scroll inside the panel.

In Moon mode the Moon card is also shown on the weather page; tapping it animates the page back
to the top (`scroll.animateScrollTo(0)`), where the moon is. Scrolling uses a custom
fling (`WeatherPage` in `HomeScreen.kt`): a fling that starts on the moon lands either back on
the moon or exactly at the start of the weather, in one motion.
