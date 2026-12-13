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
   between Home, Locations, Search, Day, Radar and Alerts with motion-aware transitions.
5. **Background work** (`work/Work.kt`) refreshes on a schedule, then updates notifications,
   widgets and Gadgetbridge.

## Main screen structure (`ui/HomeScreen.kt`)

```
HomeScreen
├─ SharedSky                one animated sky behind all pages; cross-fades while you swipe
├─ HorizontalPager          one WeatherPage per place
│   └─ WeatherPage
│       ├─ Column (scroll)  [MoonHero] · Header · alert · hourly · nowcast · 10-day · tiles · …
│       ├─ top fade         dark gradient under the status bar
│       └─ location pill    appears once you scroll past the header
├─ BottomBar                locations/menu · page dots · search
└─ AquiloDrawer             locations, radar, share, import/export, settings
```

Each card is a `GlassCard` (`ui/Components.kt`). It shows the blurred sky behind it, which it
gets through `LocalGlass`.

## Moon mode

When it's on, each page starts with `MoonHero` (`ui/MoonHero.kt`). With **Moon lover** also on,
`MoonLoreSection` follows it, with text from `data/MoonLore.kt`. The night picked on the timeline
(`moonOffset`) is held by `WeatherPage`, so the moon and the lore show the same night.

With Moon mode off, tapping the Moon card opens `MoonScreen` (`Screen.Moon`): the same `MoonHero`
filling one non-scrolling screen, plus `MoonLoreTabs` when Moon lover is on. The tab card stacks all
four tabs so it is always as tall as the tallest one, and switching never resizes the layout.

With Moon lover on, a **Hide details** button in the top bar collapses the tabs
(`AnimatedVisibility`, remembered in the small `ui` preferences file by `LorePrefs`). The moon
area takes the freed space. The button itself is `LoreToggle`.

In Moon mode the Moon card is also shown on the weather page; tapping it animates the page back
to the top (`scroll.animateScrollTo(0)`), where the moon is. Scrolling uses a custom
fling (`WeatherPage` in `HomeScreen.kt`): a fling that starts on the moon lands either back on
the moon or exactly at the start of the weather, in one motion.
