# Aquilo

*Aquilo* is Latin for the north wind.

Aquilo is a free and open-source Android weather app with a clean, familiar layout, animated
skies and home-screen widgets. It uses only open data and has no ads, no trackers, no accounts
and no Google Play Services.

**[Website](https://lionblaze55.github.io/aquilo/)** ·
**[Download the latest APK](https://github.com/lionblaze55/aquilo/releases/latest)** ·
**[Wiki](https://lionblaze55.github.io/aquilo/wiki/)** ·
[Changelog](CHANGELOG.md)

<p>
  <img src="site/assets/shots/home-partly.webp" width="220" alt="Main screen">
  <img src="site/assets/shots/home-rain-night.webp" width="220" alt="Rain at night">
  <img src="site/assets/shots/moon-view.webp" width="220" alt="Moon view">
</p>

Needs Android 8.0 or newer. Download the APK from the releases page and open it on your phone;
updates install over the top.

## Features

- **A sky that follows the weather.** It's painted for the real height of the sun, with clouds, rain, snow
  and a moon in its actual phase. You can turn the animations down or off.
- **Forecasts** by the hour and for 10 days, and rain in the next two hours. Tap a day for its charts.
- **Details** for UV, humidity, wind, feels like, pressure, visibility, precipitation, sunshine, the sun and
  air quality. Each has a page of its own.
- **Radar and satellite.** No API key needed.
- **Weather warnings** for the US from the National Weather Service.
- **Seven widgets.** Each can have its own place, background and transparency.
- **Moon mode** with a big moon and any night of the next month. Moon lover adds folk tradition.
- **Notifications** for the temperature, the daily forecast and warnings.
- **Watches and bands** through Gadgetbridge.
- **Your choice** of units and of 13 forecast models.
- **Backup** of settings and places to a file.

How to use all of it is in the [wiki](https://lionblaze55.github.io/aquilo/wiki/).

## Working on it

[Start here](docs/Start-here.md) takes you from nothing to your first change.
[Recipes](docs/Recipes.md) has steps for adding, changing, removing and fixing things, and the
[File guide](docs/File-guide.md) says what every file does. The rest is in [`docs/`](docs/Home.md). What
changed in each version is in the [changelog](CHANGELOG.md).

## Data sources

The weather comes from Open-Meteo and the US National Weather Service. Radar is from RainViewer and
satellite pictures are from NASA. [Data sources](docs/Data-sources.md) has the full list with the rules for
using each one. The credits are also in the app.

## Building

You need JDK 17 or newer and the Android SDK. Missing parts of the SDK are downloaded by
the first build.

```
./gradlew assembleDebug                    # a test build, in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest lintDebug      # all checks
```

The tests compare every screen with a saved picture, so a change you didn't mean to make shows up.
[Testing](docs/Testing.md) explains them.
How releases are made is in [Releasing](docs/Releasing.md).

## License

Aquilo is free software, released under the [GNU General Public License v3.0](LICENSE).
Third-party notices are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

If you like it, you can [support development on Ko-fi](https://ko-fi.com/lionblaze55).
