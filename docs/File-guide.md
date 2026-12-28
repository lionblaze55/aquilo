# File guide

What every file is for. `DocsTest` fails when a code file is missing here, so when you add one, add a
line for it too.

The code is in `app/src/main/java/io/github/lionblaze55/aquilo/`. To find where something on screen
comes from, search the code for the words you see.

## The app itself

| File | What it does |
|---|---|
| `AquiloApp.kt` | Starts the app and holds the settings, places and weather that everything else uses |
| `MainActivity.kt` | The window. It only opens the first screen |
| `SettingsActivity.kt` | The window for the settings and About screens |

## data: what the weather is

| File | What it does |
|---|---|
| `Models.kt` | The weather itself: places, hours, days, air quality and warnings |
| `WeatherRepository.kt` | Gets the weather for a place and keeps the last answers |
| `SavedWeather.kt` | What's kept on the phone for each place |
| `Conditions.kt` | Turns weather codes into a name, an icon and a kind of sky |
| `Summary.kt` | The sentences, like "Rain starting in about 20 min" |
| `Units.kt` | The units, and writing numbers in them |
| `Astronomy.kt` | Where the sun and moon are |
| `MoonLore.kt` | Moon lover's texts |
| `Settings.kt` | Every setting, its default and how it's saved |
| `PlaceStore.kt` | The saved places and the current location |
| `LocationHelper.kt` | Asks the phone where it is |
| `Backup.kt` | Export and import |
| `AppUpdater.kt` | Looks for a new version, downloads it and starts the installer |
| `UpdateSession.kt` | How far an update is, for the popup |
| `Clock.kt` | The time. Tests can stop it |
| `Attempt.kt` | Runs something that may fail, and writes to the log if it does |
| `Licenses.kt` | The licence texts in About |

### data/services: who we ask

| File | What it does |
|---|---|
| `Http.kt` | Downloads, and helpers to read the answers |
| `OpenMeteo.kt` | The forecast |
| `AirQualityService.kt` | Air quality and pollen |
| `WeatherAlerts.kt` | Official warnings in the US |
| `PlaceSearch.kt` | Finding cities, and the name of a location |

## ui: what you see

| File | What it does |
|---|---|
| `MainViewModel.kt` | Holds what the screens show, and refreshes it |
| `Theme.kt` | The app's colours and the tint of frosted cards |
| `Components.kt` | Frosted cards, titles and list screens, shared by everything |
| `SkyScreen.kt` | The layout of a page over the sky, for the tile and day pages |
| `DrawingHelpers.kt` | Small things that several cards draw |
| `Motion.kt` | Whether to animate |
| `AppIcons.kt` | Icons on buttons and in menus |
| `WeatherIconPainter.kt` | Draws the weather icons |
| `LocationsScreen.kt` | The list of places |
| `SearchScreen.kt` | Finding a city |
| `AlertsScreen.kt` | The full text of warnings |
| `UpdateDialog.kt` | The update popup |

### ui/app: which screen is open

| File | What it does |
|---|---|
| `Screen.kt` | The list of screens, and going back |
| `AppRoot.kt` | Shows the open one |
| `AppActions.kt` | What the main screen can open or start |

### ui/home: the main screen

| File | What it does |
|---|---|
| `HomeScreen.kt` | Swiping between places, and the bottom bar |
| `WeatherPage.kt` | One place's page. The order of the cards is here |
| `PageHeader.kt` | The big temperature |
| `PageScroll.kt` | What scrolling does to the header, the moon and the sky |
| `SharedSky.kt` | The sky behind the pages |
| `Drawer.kt` | The menu |
| `Welcome.kt` | The first start, and the page when there are no places |

### ui/cards: the cards on that page

| File | What it does |
|---|---|
| `AlertBanner.kt` | The weather warning |
| `HourlyCard.kt` | Hourly forecast |
| `NowcastCard.kt` | Rain in the next two hours |
| `DailyCard.kt` | 10-day forecast |
| `SunCard.kt` | Sunrise and sunset |
| `AirCards.kt` | Air quality and pollen |
| `MoonCard.kt` | The moon |
| `RadarCard.kt` | The way to the map |
| `Footer.kt` | Credits and the time of the last update |

### ui/tiles: the small tiles and their pages

| File | What it does |
|---|---|
| `TileKind.kt` | The list of tiles, and what a tile needs |
| `TileGrid.kt` | The tiles on the main page |
| `TileScreen.kt` | The page behind a tile |
| `DayChart.kt` | The chart with the slider on that page |
| `Dials.kt` | The scale, compass and pressure gauge |
| `PageCards.kt` | Cards that several pages share |
| `UvTile.kt`, `HumidityTile.kt`, `WindTile.kt`, `FeelsLikeTile.kt`, `PressureTile.kt`, `VisibilityTile.kt`, `PrecipitationTile.kt`, `SunshineTile.kt`, `SunTile.kt`, `AirTile.kt` | One tile each |

### ui/day: the page for one day

| File | What it does |
|---|---|
| `DayScreen.kt` | The page |
| `MetricChart.kt` | Its chart, and the list of what it can show |

### ui/moon: the big moon

| File | What it does |
|---|---|
| `MoonHero.kt` | The moon with its details, for Moon mode and the moon page |
| `MoonTimeline.kt` | The 30 nights along the bottom |
| `MoonLoverBar.kt` | Moon lover's four buttons |

### ui/radar: the map

| File | What it does |
|---|---|
| `RadarScreen.kt` | The screen and its controls |
| `MapLayers.kt` | Where the pictures come from |
| `RadarFrames.kt` | The radar's frames, and playing them |
| `MapCamera.kt` | Where you're looking, and finger movements |
| `TileView.kt` | Which pictures that needs |
| `TileSource.kt` | One set of map pictures |
| `TileStore.kt` | Downloads and keeps them |
| `TilePainter.kt` | Draws them |

### ui/sky: the sky and moon

How they work together is in [The sky](The-sky.md).

| File | What it does |
|---|---|
| `SkyColors.kt` | The colours. Change them here |
| `Scene.kt` | How much cloud, rain and snow. Change it here |
| `WeatherBackground.kt` | The whole sky, put together |
| `Landscape.kt` | Paints the part that stands still |
| `SkyArt.kt` | Clouds, snowflakes and drops as pictures |
| `DrawSky.kt` | Draws clouds, stars, fog and lightning |
| `DrawFalling.kt` | Draws rain and snow |
| `SunArt.kt` | Where the sun goes, and drawing it |
| `DrawMoon.kt`, `MoonRender.kt` | The moon: putting it on screen, and lighting it |
| `Noise.kt` | The maths behind clouds |

## settings: the settings screens

| File | What it does |
|---|---|
| `SettingsFragment.kt` | Every row, group by group |
| `PreferenceBuilders.kt` | Short ways to add a row |
| `AboutFragment.kt` | About |

## widget: home screen widgets

How they work is in [How widgets work](Widgets.md).

| File | What it does |
|---|---|
| `Widgets.kt` | The seven widgets |
| `WidgetParts.kt` | What they share |
| `BaseWidget.kt` | Loads the data and opens the app when tapped |
| `WidgetUpdater.kt` | Redraws them |
| `WidgetSettings.kt` | What someone chose for a widget |
| `WidgetConfigActivity.kt` | The screen where they choose |

## work: in the background

| File | What it does |
|---|---|
| `Scheduler.kt` | When jobs run |
| `Workers.kt` | What the jobs do |
| `Notifier.kt` | The notifications |
| `Gadgetbridge.kt` | Sends the weather to watches |

## Outside the code

| Place | What it is |
|---|---|
| `app/build.gradle.kts` | The version number, and how the app is built |
| `gradle/libs.versions.toml` | The libraries and their versions |
| `app/src/main/AndroidManifest.xml` | What Android has to know: permissions, windows and widgets |
| `app/src/main/res/` | Widget sizes and previews, the app icon and names |
| `app/src/main/assets/` | The map of the moon |
| `app/proguard-rules.pro` | What release builds may not leave out |
| `app/lint.xml` | Warnings we've decided to ignore, and why |
| `app/src/test/` | The [tests](Testing.md) |
| `docs/` | This wiki |
| `site/` | The website |
| `tools/` | Making a release |
| `.github/` | What GitHub does by itself |
