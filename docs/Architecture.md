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
   between Home, Locations, Search, Day, Radar, Alerts and Moon with motion-aware transitions.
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

## Today counts only what's still ahead

Anything that describes today uses `WeatherBundle.todayAhead()` (`data/Models.kt`) instead of the
raw daily entry. It rebuilds today from the current conditions and the hourly forecast between
now and midnight: the high and low, the day and night icons, the chance and amount of rain or
snow, UV and wind. A morning low, a shower that has already passed or a midday high once it's
cooling off are all left out, so nothing on screen talks about weather that already happened.
When the daylight is over, `dayOver` is set and only tonight is shown.

It feeds the header's high and low, the summaries (`Summary.headline` says "High of 50° later
today" only while the high is still to come, otherwise "Falling to 38° tonight", using
`tonightLow()`), the first row of the 10-day forecast (`forecastDays`), the day details screen
for today (hours from now, "Rest of today" and "Tonight"), the widgets, the notifications and
Gadgetbridge. Sunrise, sunset and the golden-hour sky still use the full day.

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
