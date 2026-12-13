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

**Main screen**
- Swipe between your locations, with page dots. Your current location is marked with a pin.
- A left-aligned header: location, large temperature, condition, high/low, "Feels like" and the
  local date and time. As you scroll, the name floats in a pill at the top left. Pull down to refresh.
  A floating bar at the bottom opens your locations and menu (left) and city search (right).
- A painted, full-screen sky. It follows the real sun position, so night, blue hour, dawn/dusk,
  golden hour and day blend smoothly, with the weather mixed in: a textured cloud field when
  it's cloudy or wet, haze in fog. The sky stays put while frosted glass cards scroll over it.
  Animated on top: cloud layers drifting with the wind, a sun that sits where it really is, a real-looking moon in its
  actual phase, twinkling stars with the odd shooting star, rain and snow at several depths that
  get heavier with the real rain or snow rate (rain slants with the real wind), fog, and lightning. With animations off, you get a still frame.
- **Moon mode** (Settings › Display): each location opens on a large moon, rendered from a real
  lunar map and lit for tonight's phase. It sweeps through the cycle into tonight's phase, then
  shows illumination, age, moonrise/moonset, distance, and the next full and new moons. Drag along
  the cycle track to preview any night of the month. The weather follows below.
- **Moon view**: tap the Moon card to open the moon on its own screen (when Moon mode is off).
- **Moon lover** (Settings › Display): adds this moon's traditional name
  (Wolf, Snow, Harvest, Hunter's… plus Blue moons and Supermoons) with its crystal, herb and colour,
  what tonight's phase is good for with a small ritual to try, the sign the moon is in, and the
  next festival on the Wheel of the Year. All folk tradition, no gods; the text is in
  `data/MoonLore.kt` and easy to edit. It follows whichever night you pick on the timeline. It sits above the timeline as a slim row of
  four buttons (Moon, Energy, Sign, Wheel) showing the headline; tap one and its details slide up
  over the moon.
- One scene behind all pages cross-fades as you swipe between cities.
- **Hourly forecast**: a written summary, a 24-hour strip with icons, a smooth temperature curve,
  precipitation chance, and sunrise/sunset slots.
- **Precipitation, next 2 hours**: a 15-minute nowcast chart, e.g. "Rain starting in about 20 min".
- **10-day forecast** with day and night icons, rain chance and high/low. Tap a day for details.
- **Detail tiles**: UV index, humidity/dew point, wind with compass and gusts, feels like, pressure
  gauge with trend, visibility, precipitation (last 24 h and next 24 h), sunshine hours.
- **Sunrise & sunset** arc, **air quality** (US or European AQI) with pollutants and a 24-hour
  forecast, **pollen** (Europe), **moon** phase and rise/set times.
- **Severe weather alerts** (US, National Weather Service) with a banner and a full alert screen.
- **Radar & satellite map**: animated precipitation radar. Live satellite (no API key) from NASA
  GIBS: GOES-East/West GeoColor and infrared plus Himawari-9 infrared, updated every 10 minutes,
  over a daily global true-colour image.

**Day details**
- Day picker, a day/night split card, the hourly strip for that day, and touch-to-scrub charts for
  temperature, feels like, precipitation, wind, UV, humidity, pressure, visibility and cloud cover.

**Navigation**
- Welcome screen on first run, followed by the location permission prompt.
- ☰ drawer with your locations and live temperatures, plus Manage locations, Add location, Radar,
  Share, Settings and About. The ⋮ menu has Refresh, Share, and Import/Export settings.
- Manage locations: weather-tinted cards. Touch and hold to select, delete, and drag to reorder.
- City search with match highlighting.

**Settings (native)**
- Built with the Android platform's own preference framework on the device-default theme, so it
  matches your phone's system settings.
- Units for temperature, wind (km/h, mph, m/s, kn, Beaufort), pressure, precipitation, distance and AQI scale.
- Forecast model choice: Best match, ECMWF, GFS/HRRR, ICON, GEM, Météo-France, UKMO, JMA, MET Norway, KNMI, DMI, BOM and CMA.
- Auto refresh, alerts display, and **Animations**: Full / Reduced (still sky, simple fades) / Off.
  Animations also turn off automatically with Android's "Remove animations".
- Notifications: temperature in the status bar, a daily forecast at a chosen time, severe weather alerts.
- **Backup**: export or import settings and saved locations as `aquilo-settings.json`.

**Home-screen widgets**
- Weather (2×2), Weather slim (4×1), Hourly forecast (4×2), Daily forecast (4×2) and Forecast (4×4).
  All are resizable, with a tap-to-refresh time.
- Per-widget settings (shown when you add a widget, or via the launcher's widget settings): location,
  background (weather colours, white, black or transparent) and a transparency slider, with a live preview.

**Watches and bands (Gadgetbridge)**
- After every refresh, sends weather to any installed Gadgetbridge app (mainline, nightly, Bangle.js)
  through Gadgetbridge's documented generic weather intent.
- Payload is WeatherSpec v4: current conditions, 10-day forecast, 24 hours, sun/moon times, moon phase,
  air quality, and every saved location (the first location is the primary one).
- Sent as both the legacy `WeatherJson`/`WeatherSecondaryJson` extras and the newer gzipped `WeatherGz` extra.
- Toggle it, or send now, under Settings › Connected devices.

## Documentation

The project wiki lives in [`docs/`](docs/Home.md) and is published on the
[website](https://lionblaze55.github.io/aquilo/wiki/): architecture, how the sky and moon are drawn,
the performance rules and log, where to change things (values marked `HAND-TUNING` in the code),
data sources and their limits, widgets, building and testing, and how releases are made. Version history is in
[CHANGELOG.md](CHANGELOG.md).

## Data sources

| What | Source | Terms |
|---|---|---|
| Forecasts, current conditions, nowcast | Open-Meteo Forecast API | CC BY 4.0 data; free API is for non-commercial use |
| Air quality and pollen | Open-Meteo Air Quality API (CAMS) | CC BY 4.0 |
| City search | Open-Meteo Geocoding (GeoNames) | CC BY 4.0 |
| Place names for GPS | Android Geocoder, falling back to OSM Nominatim | Nominatim usage policy (≤1 req/s, identifying User-Agent) |
| Alerts (US) | api.weather.gov | US government work, public domain |
| Precipitation radar | RainViewer public API (free tier: zoom ≤ 7, no key) | Attribution required |
| Live satellite (GOES-East/West GeoColor and infrared, Himawari-9 infrared, every 10 min) and daily true colour (VIIRS) | NASA GIBS, no key | NASA open data, attribution requested |
| Base map | NASA GIBS VIIRS Black Marble, no key | NASA open data, attribution requested |
| Moon surface map (bundled) | Solar System Scope 2k Moon texture | CC BY 4.0 |

All attributions are shown in the app (main screen footer, radar map, About).

## Building

Requirements: JDK 17+ and the Android SDK (platform 35).

```
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # minified; signed with the release key if configured, else the debug key
```

Official releases are built and signed by GitHub Actions when the version changes on `main`;
see [Releasing](docs/Releasing.md).

`./gradlew testDebugUnitTest` renders screenshots of the main screens and widgets with sample data into
`app/build/screens/` (Robolectric). It also checks the Gadgetbridge payload.

## Project layout

```
data/     Models, Open-Meteo/NWS parsing, repository + disk cache, settings, places, backup,
          location, astronomy, summaries, licence notices
ui/       Compose screens: home + drawer, cards, tiles, day details, locations/search, alerts, radar,
          animated sky, icon painter (shared with widgets and notifications)
widget/   Glance widgets and the widget settings screen
work/     WorkManager refresh, daily forecast, notifications, Gadgetbridge, scheduling
SettingsActivity.kt   Native settings and About
```

The app uses the system font. Third-party notices are in `THIRD_PARTY_NOTICES.md`.

## License

Aquilo is free software, released under the [GNU General Public License v3.0](LICENSE).
Third-party notices are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

If you like it, you can [support development on Ko-fi](https://ko-fi.com/lionblaze55).
