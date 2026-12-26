# Recipes

Steps for common jobs. File names are inside `app/src/main/java/io/github/lionblaze55/aquilo/`
unless they start with something else. When you're done, always run
`./gradlew testDebugUnitTest lintDebug`.

## Add a setting

1. `data/Settings.kt`: add a field with its default to `AppSettings`.
2. In the same file add a line to `ALL_SETTINGS`. The text in quotes is its key.
3. `settings/SettingsFragment.kt`: add a row with the same key.
4. Use it. On a screen, read it from the `settings` that's passed in. Anywhere else, use
   `AquiloApp.settings.value`.
5. `app/src/test/.../SettingsTest.kt`: add the field to `everythingChanged()`.

`SettingsTest` tells you which step you forgot. Never change the key of a setting that's been
released, or people lose what they chose.

## Add a tile

1. Copy `ui/tiles/HumidityTile.kt` and rename it. Fill in what the tile shows, what its page charts
   and the "About" text.
2. Add a line to `TileKind` in `ui/tiles/TileKind.kt`.
3. If the value isn't downloaded yet, ask for it in `data/services/OpenMeteo.kt` and add it to
   `HourlyPoint` or `CurrentWeather` in `data/Models.kt`. The
   [Open-Meteo docs](https://open-meteo.com/en/docs) list what there is.
4. Save the new pictures with `-PupdateScreens`.

The page, the chart, the slider and the tests pick it up by themselves.

## Add a card to the main page

1. Make a file for it in `ui/cards/`. Start from a small one like `NowcastCard.kt`.
2. Put it where you want it in `PageContent()` in `ui/home/WeatherPage.kt`.

That function is also the place to move or remove a card.

## Add a screen

1. `ui/app/Screen.kt`: add it to `Screen`, `save()` and `restoreScreen()`.
2. `ui/app/AppRoot.kt`: show it in `ScreenContent()`.
3. Open it with `nav.open(...)`. For something on the main page, add a line to `HomeActions`.
4. Visit it in `AppTest`, which walks through every screen.

## Add a widget

1. `widget/Widgets.kt`: write a class that extends `BaseWidget`, with a receiver under it. Add it to
   `AllWidgets`.
2. `app/src/main/res/xml/`: copy a `widget_....xml` and set its size.
3. `app/src/main/res/layout/`: copy a `widget_preview_....xml`. It's the picture in the widget picker.
4. `app/src/main/res/values/strings.xml`: add its name.
5. `app/src/main/AndroidManifest.xml`: copy one of the widget `<receiver>` blocks.
6. Add it to both lists in `WidgetRenderTest`.

Read [Widgets](Widgets.md) if something doesn't show up.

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
