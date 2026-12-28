# Recipes

Steps for common jobs. File names are inside `app/src/main/java/io/github/lionblaze55/aquilo/`
unless they start with something else. When you're done, always run
`./gradlew testDebugUnitTest lintDebug`. It also tells you if you forgot a step.

**Add:** [a setting](#add-a-setting) · [a tile](#add-a-tile) · [a card](#add-a-card-to-the-main-page) ·
[a screen](#add-a-screen) · [a widget](#add-a-widget) · [a forecast value](#add-a-value-from-the-forecast) ·
[a chart](#add-a-chart-to-the-day-page) · [a unit](#add-a-unit) · [a notification](#add-a-notification) ·
[a map layer](#add-a-map-layer) · [a kind of sky](#add-a-kind-of-sky)

**Change:** [how something looks](#change-how-something-looks) · [the words](#change-the-words) ·
[a default](#change-a-default) · [the language](#translate-the-app)

**Remove:** [a part of the app](#remove-something)

**Fix:** [a crash](#fix-a-crash) · [a weather service](#when-a-weather-service-stops-working) ·
[an update that fails](#update-libraries) · [your own mistake](#undo-a-change)

## Add a setting

1. `data/Settings.kt`: add a field with its default to `AppSettings`.
2. In the same file add a line to `ALL_SETTINGS`. The text in quotes is its key.
3. `settings/SettingsFragment.kt`: add a row with the same key.
4. Use it. On a screen, read it from the `settings` that's passed in. Anywhere else, use
   `AquiloApp.settings.value`.
5. `app/src/test/.../SettingsTest.kt`: add the field to `everythingChanged()`.
6. `docs/Settings.md`: explain it to the people who use it.

`SettingsTest` tells you which step you forgot. Never change the key of a setting that's been
released, or people lose what they chose.

## Add a tile

1. If the value isn't downloaded yet, [add it to the forecast](#add-a-value-from-the-forecast) first.
2. Copy `ui/tiles/HumidityTile.kt` and rename the file and the `object` in it. Give any helper function
   you copied a new name too. Fill in what the tile shows, what its page charts and the "About" text.
3. Add a line to `TileKind` in `ui/tiles/TileKind.kt`. The order there is the order on screen.
4. Save the new pictures with `-PupdateScreens`.

The page, the chart, the slider and the tests pick it up by themselves.

## Add a card to the main page

1. Make a file for it in `ui/cards/`. Start from a small one like `NowcastCard.kt`.
2. Put it where you want it in `PageContent()` in `ui/home/WeatherPage.kt`.
3. Add it to `cards()` in `ScreenshotTest.kt` and save the pictures with `-PupdateScreens`.

That function is also the place to move or remove a card.

## Add a screen

1. `ui/app/Screen.kt`: add it to `Screen`, `save()` and `restoreScreen()`.
2. `ui/app/AppRoot.kt`: show it in `ScreenContent()`. Has it no sky behind it? Then add it to
   `isOverSky` as well, so the clock at the top of the phone stays readable.
3. Open it with `nav.open(...)`. For something on the main page add a line to `HomeActions` in
   `ui/home/HomeScreen.kt` and fill it in in `ui/app/AppActions.kt`. `ScreenshotTest.kt` makes one of
   those too and needs another `{}`.
4. Visit it in `AppTest.kt`, which walks through every screen.

## Add a widget

1. `widget/Widgets.kt`: write a class that extends `BaseWidget`, with a receiver under it. Add it to
   `AllWidgets`.
2. `app/src/main/res/xml/`: copy a `widget_....xml` and set its size.
3. `app/src/main/res/layout/`: copy a `widget_preview_....xml`. It's the picture in the widget picker.
4. `app/src/main/res/values/strings.xml`: add its name.
5. `app/src/main/AndroidManifest.xml`: copy one of the widget `<receiver>` blocks.
6. `app/src/test/`: add it to `samples` in `WidgetRenderTest.kt` and its receiver to the list in
   `NamesTest.kt`. Save the new picture with `-PupdateScreens`.
7. `docs/Home-screen-widgets.md`: add it to the table.

Read [Widgets](Widgets.md) if something doesn't show up.

## Add a value from the forecast

The [Open-Meteo docs](https://open-meteo.com/en/docs) list what there is.

1. `data/services/OpenMeteo.kt`: add its name to `HOURLY`, `DAILY` or `CURRENT`.
2. `data/Models.kt`: add a field to `HourlyPoint`, `DailyPoint` or `CurrentWeather`. Put it last with a
   default, like `val sunshineSec: Double = Double.NaN`. Then nothing else has to change.
3. Back in `OpenMeteo.kt`: fill the field in `hourly()`, `daily()` or `current()`.
4. Give it a value in `app/src/test/.../Fixture.kt`, so the pictures show something.

Not every forecast model has every value. Decide what to show when it's missing. See
[Missing values](Architecture.md#missing-values).

## Add a chart to the day page

Add a line to `Metric` in `ui/day/MetricChart.kt`. Its comment explains the parts.

## Add a unit

1. `data/Units.kt`: add it to its list, for example `WindUnit`.
2. Build the app. It won't until you've added the new unit everywhere it matters, and the errors take you
   there.
3. `settings/SettingsFragment.kt`: temperature, precipitation and distance list their choices in
   `units()`, so add it there. Wind and pressure pick it up by themselves.
4. Add a line to `UnitsTest.kt` that checks the sum.

All weather is kept in °C, km/h, hPa, mm and metres. Units only matter when something is shown.

## Add a notification

1. `work/Notifier.kt`: copy `daily()` and change what it says. Give it an id of its own next to
   `ID_DAILY`, or it replaces another one. For a kind that people can turn off separately in their
   phone's settings, add a channel in `createChannels()`.
2. Call it. After every refresh is `updateAll()` in the same file. At a fixed time is a job, like
   `DailyWorker` in `work/Workers.kt`.
3. [Add a setting](#add-a-setting) to turn it on, off by default. Put `.guard(REQ_NOTIF)` behind its row,
   which asks for permission.

Remember what you've already told someone, like `alerts()` does. Otherwise they get it again after every
refresh.

## Add a map layer

1. `ui/radar/MapLayers.kt`: copy `LiveInfrared` or `BaseMap` and change the address. Add a line to `Layer`
   with the name on the button and who made the pictures.
2. `ui/radar/RadarScreen.kt`: add it in the two places that list what each `Layer` shows. The app won't
   build until you do.
3. Read the service's rules and add it to [Data sources](Data-sources.md).

The pictures have to be ordinary web map tiles: 256 pixels, with a zoom, x and y in the address.

## Add a kind of sky

1. `data/Conditions.kt`: add it to `Sky` and say in `sky()` which weather codes use it.
2. Build the app. The errors take you to the tables that need a line for it: `SkyColors.kt`, `Scene.kt` and
   `Landscape.kt` in `ui/sky/`.
3. Add it to `cells` in `skies()` in `ScreenshotTest.kt` and save the pictures with `-PupdateScreens`. Then
   look at `14_skies.png` in `app/build/screens/`.

A new weather icon works the same way: `IconKind` in `Conditions.kt`, then draw it in
`ui/WeatherIconPainter.kt`.

## Change the words

Search the code for the words you see and change them. Weather names, sentences and Moon lover's texts
have [files of their own](#change-how-something-looks).

If a test looked for the old words, it tells you. Change them there too.

## Change a default

The defaults of settings are in `AppSettings` in `data/Settings.kt`. Units depend on the region and are in
`defaults()` below it. People who already have the app keep what they had.

## Translate the app

The app is only in English and its words are in the code. For another language they'd have to move to
`app/src/main/res/values/strings.xml` first. That's a big job but not a hard one. Do it one screen at a
time: move the words, use `stringResource(R.string...)` and check that the pictures didn't change. Then
Android Studio's Translations Editor can add languages.

Dates, days of the week and decimal commas already follow the phone's language.

## Remove something

Delete it and build the app. The errors show what still uses it.

- **A card**: its line in `PageContent()` in `ui/home/WeatherPage.kt`, then its file.
- **A tile**: its line in `TileKind`, then its file.
- **A setting**: its field, its line in `ALL_SETTINGS`, its row and its line in `SettingsTest.kt`. What
  people had chosen stays in their file and is ignored.
- **A widget**: undo the steps for [adding one](#add-a-widget). It disappears from the home screens of
  people who use it, so think twice.
- **A weather service**: first the cards and the tile that show its data. Then its file in `data/services/`
  and what the errors show in `data/WeatherRepository.kt` and `data/SavedWeather.kt`. Take it out of
  [Data sources](Data-sources.md), the credits and `site/pages/privacy.md` too.

Then run the tests. They still look for what's gone, so take it out of those that fail. Save the pictures
with `-PupdateScreens` and remove it from this wiki.

## Fix a crash

1. Get the crash report. With a cable, run `adb logcat -b crash`. Without one, use "Bug report" in
   the phone's developer options.
2. Find the first line that has `io.github.lionblaze55.aquilo` in it. That's the file and line that
   crashed.
3. Look at the code of the version that crashed, since lines move: `git checkout v1.5.0`
4. Write a test that crashes the same way. Then fix it and see the test pass.

Widgets don't crash. They show "Can't load widget" and write the reason to the log:
`adb logcat -s AquiloWidget`. Other small failures that the app carries on after are under
`adb logcat -s Aquilo`.

## When a weather service stops working

First open the service's address in a browser. You can see the exact addresses in the files below.

| What broke | File |
|---|---|
| Everything. The app says it couldn't update | `data/services/OpenMeteo.kt` |
| Visibility only | `Visibility` in `data/services/OpenMeteo.kt` |
| Air quality or pollen | `data/services/AirQualityService.kt` |
| Weather warnings | `data/services/WeatherAlerts.kt` |
| Searching for a city, or the name of the current location | `data/services/PlaceSearch.kt` |
| Radar | `ui/radar/RadarFrames.kt` and `MapLayers.kt` |
| Satellite or the dark map | `ui/radar/MapLayers.kt` |

- **It answers but something is missing.** The service probably renamed a field. Change the name in
  `read()`.
- **It wants a key now, or it's gone.** Find another service and write a file like the one it
  replaces: `url()` makes the address and `read()` turns the answer into our own types from
  `data/Models.kt`. Nothing else in the app has to change.
- Check the new service's rules first. Then update [Data sources](Data-sources.md), the credits in
  the app (`ui/cards/Footer.kt` and `settings/AboutFragment.kt`) and `THIRD_PARTY_NOTICES.md`.

Air quality, warnings and visibility are extras. The app works without them, so you can remove a dead
one now and replace it later.

## Update libraries

GitHub opens a pull request when a library has a new version (`.github/dependabot.yml`). If the
checks pass, merge it. If they fail:

- **"compile against version 37 or later" or similar**: raise `compileSdk` in `app/build.gradle.kts`
  to that number. For 37.2 that's `release(37) { minorApiLevel = 2 }`.
- **"Minimum supported Gradle version" or "maximum recommended compile SDK"**: the tools that build
  the app are too old. Merge the "kotlin-and-build" pull request first, then try the others again.
- **A picture changed a little everywhere**: the library draws text slightly differently. Look at a
  few pictures and save the new ones with `-PupdateScreens`.
- **"Received status code 429" or "Could not find" for something that exists**: the download server is
  busy. Wait an hour and run the checks again.
- **"is deprecated"**: it still works. Don't take the suggested replacement blindly, since it may behave
  differently. Try it on a phone.
- **Anything you can't work out**: close the pull request. An older version keeps working. You can
  try again with the next one.

Versions are in `gradle/libs.versions.toml`.

Once a year raise `targetSdk` too. Android's page on
[behaviour changes](https://developer.android.com/about/versions) says what to test.

## Undo a change

| Where it is | How to undo it |
|---|---|
| Not committed yet | `git checkout .` throws away every change since the last commit |
| Committed or merged | `git log --oneline` shows the changes. `git revert` with the number in front undoes one |
| In a release | See [If a release is broken](Releasing.md#if-a-release-is-broken) |

To find out which change broke something, use `git bisect`. It takes you back and forth between versions
and you say which ones are good.

## Make a release

See [Releasing](Releasing.md).

## Change how something looks

| What | Where |
|---|---|
| Colours of the sky | the table in `ui/sky/SkyColors.kt` |
| How much cloud, rain and snow each kind of weather shows | the table in `ui/sky/Scene.kt` |
| Card corners and text colours | `ui/Components.kt` |
| The tint of the frosted cards | `glassTint()` in `ui/Theme.kt` |
| Weather icons | `ui/WeatherIconPainter.kt` |
| Icons on buttons and in menus | `ui/AppIcons.kt` |
| Weather names like "Partly cloudy" | `data/Conditions.kt` |
| Sentences like "Rain starting in about 20 min" | `data/Summary.kt` |
| Moon lover's texts | `data/MoonLore.kt` |
| Radar speed, zoom and strength | the top of `RadarFrames.kt`, `MapCamera.kt` and `MapLayers.kt` in `ui/radar/` |
| How often the app looks for updates | `AUTO_CHECK_GAP_MS` in `data/AppUpdater.kt` |
| The website | `site/` |
