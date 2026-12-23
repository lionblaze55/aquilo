# Customizing: where to change things

Search the code for **`HAND-TUNING`** to find the values meant for hand-editing.

| I want to change… | Where |
|---|---|
| Sky colours at night, dusk, day | `KEYS` table in `ui/Theme.kt` |
| How grey or dark each weather makes the sky | `weatherShift()` in `ui/Theme.kt` |
| How cloudy the painted sky is per weather | `Landscape.cover()` in `ui/WeatherBackground.kt` |
| How solid the near and far cloud layers are, default raindrops and snowflakes; fog; lightning | `scene()` table in `ui/WeatherBackground.kt` |
| How the sun looks | `SunArt` in `ui/WeatherBackground.kt` |
| Drifting cloud texture (cloud size, how much is cloud, shading) | `SkyArt.cloudLayer()` in `ui/WeatherBackground.kt` |
| Cloud layer speed and height on screen | the `drawCloudLayer` calls in `WeatherBackground` |
| Snowflake size, fall speed and softness | `drawSnow()` in `ui/WeatherBackground.kt` |
| Snow crystal designs | `SkyArt.flakeBitmap()` in `ui/WeatherBackground.kt` |
| Moon look (contrast, warmth, terminator softness), night and day | `MoonRender.sphere()` and `render()` in `ui/MoonRender.kt` |
| When the moon switches to its daytime look | `moonDaylight()` in `ui/MoonHero.kt` |
| How strongly the sun shows through cloud | `bakedSun()` and the `sunLight` line in `Landscape.paint()` (`ui/WeatherBackground.kt`) |
| Frosted card tint | `glassTint()` in `ui/Theme.kt` |
| Card corner radius | `CardShape` in `ui/Components.kt` |
| Header layout (name, temperature, lines below) | `Header()` in `ui/HomeScreen.kt` |
| Order of cards on the main screen | the scrolling `Column` in `WeatherPage()` in `ui/HomeScreen.kt` |
| Moon timeline (nights shown, labels) | `MoonTimeline()` in `ui/MoonHero.kt` |
| How tall Moon mode's moon area is (room left for the bottom bar) and the moon's largest size | `heroPx` in `WeatherPage()` (`ui/HomeScreen.kt`) and the `Canvas` size in `MoonHero()` |
| Moon mode's own sky (clear, no sun or clouds) and when it fades to the real sky | `MoonSky()` and `nightK` in `ui/HomeScreen.kt` |
| Moon lover text: phase meanings and rituals, monthly moon names, correspondences, signs, Wheel of the Year | tables in `data/MoonLore.kt` |
| Moon lover buttons (symbols, headlines) and the details panel | `LoreChips()` and `LoreSheet()` in `ui/MoonHero.kt` |
| Moon view (from the Moon card) | `MoonScreen()` in `ui/MoonHero.kt` |
| Update popup wording and buttons | `UpdateCard()` in `ui/UpdateDialog.kt` |
| How often the app checks for updates | `AUTO_CHECK_GAP_MS` in `data/AppUpdater.kt` |
| Detail page charts, readouts and day summaries | `buildPage()` in `ui/DetailPages.kt` |
| Detail page extras (scales, compass, sun times) and About text | `Extras()` and `about()` in `ui/DetailPages.kt` |
| Weather descriptions ("Partly cloudy") | `data/Conditions.kt` |
| Sentences like "Rain starting in about 20 min" | `data/Summary.kt` |
| Radar zoom, opacity, tile memory, playing speed | `HAND-TUNING` block in `ui/RadarScreen.kt` |
| Map downloads at once, disk cache size | `WORKERS` and `DISK_BYTES` in `ui/MapTiles.kt` |
| Widget layouts | the widget classes in `widget/Widgets.kt` |
| Default settings | `AppSettings` in `data/Stores.kt` |
| Website text, look and time-of-day sky | `site/pages/index.html`, `site/assets/style.css`, `site/assets/site.js` (see [Releasing](Releasing.md#the-website)) |
| A new setting | field in `AppSettings` → row in `SettingsActivity.kt` |
| Animation level behaviour | `Motion` in `data/Stores.kt`, `ui/Motion.kt` |
| Raindrops and snowflakes for a given rain or snow rate | `dropsFor()` and `flakesFor()` in `ui/WeatherBackground.kt` |
| How much the sun glows through cards | `withSunGlow()` in `ui/WeatherBackground.kt` |
| What counts as "the rest of today" for summaries and today's rain chance (until midnight; tonight's low until 9 AM) | `todayAhead()` and `tonightLow()` in `data/Models.kt` |
