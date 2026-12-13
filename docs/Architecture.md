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

When it's on, each page starts with `MoonHero` (`ui/MoonHero.kt`). The night picked on the
timeline (`moonOffset`) is held by `WeatherPage`.

With Moon mode off, tapping the Moon card opens `MoonScreen` (`Screen.Moon`): the same `MoonHero`
filling one non-scrolling screen.

With **Moon lover** on, `MoonHero(lore = true)` adds `MoonLoreRow` under the timeline, in both
places: four buttons (Moon, Energy, Sign, Wheel) that each show their headline, with text from
`data/MoonLore.kt`. Tapping one opens its details in a card below (`AnimatedContent`); tapping it
again closes it. Nothing is open at first. The moon canvas has `weight(1f)`, so it shrinks to make
room while a section is open and grows back when it closes. Long sections scroll inside their card.

In Moon mode the Moon card is also shown on the weather page; tapping it animates the page back
to the top (`scroll.animateScrollTo(0)`), where the moon is. Scrolling uses a custom
fling (`WeatherPage` in `HomeScreen.kt`): a fling that starts on the moon lands either back on
the moon or exactly at the start of the weather, in one motion.
