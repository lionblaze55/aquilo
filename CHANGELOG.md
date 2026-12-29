# Changelog

## 1.5.5
- Long names like "Snow and some rain" aren't cut off any more on the page of a day, in the list of places
  and in widgets. That also goes for phones with large text.
- The slim widget shows the high and low on a line of their own.
- The low, chance of rain and wind for a night go on until the next morning, like its icon. Before, they
  stopped at midnight, so a night could show snow next to a low that was too warm for it.

## 1.5.4
- New icons for rain and snow together: one for mostly rain and one for mostly snow.
- The icon for a day or night shows what most of it is like. Before, one hour of snow was enough to turn
  a rainy day into a snow day.
- A short shower on a bright day keeps the sun in its icon.
- Freezing rain has an icon with ice, so it can't be mistaken for rain and snow.
- All weather icons are redrawn to match: the same cloud, the same spacing and the same size of drops and
  flakes.
- Snowflakes can be seen on white widgets.
- "Rain starting in about 20 min" also says when it's rain and snow or freezing rain.

## 1.5.3
- Aquilo asks if it may show notifications. On Android 13 and newer it never did, so severe weather
  warnings could be turned on in Settings and still not show up. **If you count on them, say yes when
  it asks.**
- If you say no, the notifications in Settings are turned off. You can turn them on there at any time.

## 1.5.2
- Going back to the main screen shows the part of it you were on. Before, it always went back to the
  top.

## 1.5.1
- Newer versions of everything the app is built with. Nothing should look or work differently, so
  please report it if something does.
- Problems the app can carry on after, like a widget that didn't redraw, are now written to the
  phone's log.

## 1.5.0
- The transparency slider for widgets works with the white and black backgrounds. It had no effect
  on those.
- Severe weather warnings go away when they expire. Some stayed on screen after that.
- Dragging, pinching and flicking the radar map is new code of our own. Double tap zooms in.
- The app is a little smaller.
- A lot of work inside the app to make it easier to look after. Nothing else should look or work
  differently, so please report it if something does.

## 1.4.3
- Loading and refreshing are much quicker. The forecast shows as soon as it arrives. Before, it
  waited for your location, air quality and weather alerts.
- Your location is checked in the background, and the weather updates again if you've moved.
- Each city's spinner stops when that city is done.
- Widgets and background updates fetch all cities at the same time.

## 1.4.2
- The radar and satellite map has new tile loading. Tiles show up as soon as they arrive. Before,
  they could stay hidden until you touched the map, which left holes.
- Moving or zooming the map shows a rougher picture while the sharp one loads instead of gaps.
- New radar frames appear while the map is open, and it keeps trying by itself after a bad
  connection.
- Satellite and infrared use whichever satellite is closest. The eastern US was getting the
  stretched edge of the western satellite's picture.
- Turning the phone keeps you on the page you were on, with the map where you left it.
- The map's cache is limited to 60 MB. The old one could reach 600 MB and is deleted.

## 1.4.1
- Severe weather warnings stay on screen when a refresh can't reach the weather service. Before,
  one failed request made them disappear. Air quality is kept the same way.
- The morning forecast notification no longer gets pushed to the next day when Android starts the
  app to send it.
- The update check runs each time you come back to the app, still at most every 6 hours. The popup
  and its download survive turning the phone.
- The "Check for updates when the app opens" switch shows its real state after an app update.
- Snow is shown in inches when precipitation is set to inches.
- Turning the phone after opening from a widget no longer jumps back to that widget's city.
- Places where the sun doesn't rise or set today say so instead of showing 12:00 AM.
- An update that can't open Android's installer shows a message instead of crashing.

## 1.4.0
- Built-in updater. When the app opens it checks GitHub for a new version, at most every 6 hours.
  The popup shows what's new and can download and install the update for you.
- The popup's "Don't show again" turns the check off. Turn it back on in Settings under App
  updates, where you can also check by hand any time.
- The weather refresh options in Settings are now under Weather updates.

## 1.3.6
- Fixed the app crashing in the background. Since 1.3.1 the widgets' 30-minute redraw crashed
  each time it ran. It now runs as a background job.
- Widget refreshes that fail just keep the last forecast instead of risking a crash.

## 1.3.5
- Visibility works with forecast models that leave it out. When the forecast has no visibility,
  Aquilo fetches it from GFS, which covers the whole world, and fills the gaps.
- Fixed a crash when tapping a tile with no data several times. A detail page with nothing to
  show now opens and says so instead of closing itself, and a quick double tap no longer opens
  the same page twice.

## 1.3.4
- Detail pages show today only. The day picker and the coming-days lists are gone, since the
  10-day forecast already sums up the other days.

## 1.3.3
- Detail pages handle gaps in the forecast. Hours without a value are left out and days with too
  few are skipped, so missing visibility no longer reads as fog and pressure never shows "NaN".
  Missing gusts and rain chances are hidden instead of showing 0 or -1%.
- "Now" on a detail page matches the tile that opened it.
- New 1×1 widget with the icon and temperature. Make it taller and the place name appears.
- Tapping a widget opens the place that widget is set to, not the first place in the list.

## 1.3.2
- The chance of rain or snow in the 10-day forecast is white like in the hourly forecast, so it
  stays readable on light skies. The forecast widgets match.

## 1.3.1
- Widgets keep up with the day. Between downloads they show the current hour from the stored
  forecast, so the temperature and sky move on even when the phone holds back background work.
  The status-bar temperature does the same.
- Widgets redraw every 30 minutes and ask for a download when the forecast is getting old.
- Tapping ↻ on a widget now downloads straight away and shows "Updating…" while it works.
  The small 2×2 widgets have the ↻ time too.

## 1.3.0
- Every tile opens a full page of its own: UV index, humidity, wind, feels like, pressure,
  visibility, precipitation, sunshine, sunrise and sunset, and air quality.
- Each page has a day picker, a big readout, and a chart of the day you can drag across with a
  time slider under it. Below that are a summary of the day, extras such as the UV and dew point
  scales, a wind compass with Beaufort force and a pressure gauge, and a short explanation.
- The sunrise and sunset page follows the sun's height through the day and lists dawn, golden
  hour, solar noon, dusk and last light, plus how daylight changes over the coming days.
- The shaded area under the sun on the Sunrise & sunset card now drops straight down from the sun.

## 1.2.18
- Widget corners now match your launcher. Aquilo marks its widget background so the launcher
  rounds it with the same curve it uses for its outline and other widgets. The picker previews
  do the same.

## 1.2.17
- Today's high, low and icons show the whole day again, as phone weather apps do, in the header,
  the 10-day forecast, day details, widgets, notifications and Gadgetbridge.
- What stays forward-looking: the summary under Hourly ("High of 50° later today" only while it's
  still ahead, otherwise where it's heading tonight), the morning notification's sentence, the UV
  peak and today's chance of rain or snow in the 10-day forecast.

## 1.2.16
- Today only shows weather that's still to come. The high and low, the icons, the chance of rain
  or snow, UV and wind for today are worked out from now until midnight. A morning low, a shower
  that already passed or an afternoon high once it's cooling off no longer appear.
- The summary says "High of 50° later today" only while the high is still ahead. After that it
  says where the temperature is heading tonight.
- In the evening, today's row in the 10-day forecast drops the daytime icon. The day details
  screen shows "Tonight" only, with a night sky, and its hours start now.
- The same applies to the header, the widgets, the notifications and Gadgetbridge.

## 1.2.15
- Fixed widgets showing "Can't load widget" after installing an update. The launcher kept the
  widget's layout from the old version, which can point at resources that moved. Aquilo now
  redraws every widget as soon as it's updated, and again the first time the new version starts.
- If a widget ever fails to draw, the reason is written to the log (tag `AquiloWidget`).

## 1.2.14
- The Moon lover buttons are now one frosted bar split into four equal sections. Each shows its
  symbol and a chevron above the headline, so names fit whole without the row running off the
  screen. The open section is lit and its chevron flips. The bar keeps its size with larger
  system fonts.
- "This moon" reads better: the other name and the full moon date are on their own lines, and
  crystal, herb and colour are listed one per line with the label on the left, instead of three
  columns that ran into each other.

## 1.2.13
- The sun no longer shines through cards and day buttons as a bright disc under the text. Behind a
  card it shows as a soft, dim glow in the frosted glass instead. The day details screen now has
  the same frosted cards as the main page, and its day buttons are frosted too.

## 1.2.12
- Fixed a thin bright vertical line through the clouds. The drifting cloud layer is drawn as
  repeating copies side by side, and they overlapped by one pixel, so that column was drawn twice.

## 1.2.11
- Moon mode: the moon area now reaches down to just above the bottom bar, so the slider sits near
  the bottom of the screen with no empty band under it. The moon itself can grow larger (up to
  360 dp, was 300) to use the extra room, in Moon mode and the moon view.

## 1.2.10
- Moon lover buttons always show their whole headline, like "Strawberry" or "Sagittarius". Each
  button is at least a quarter of the row and grows to fit; if all four don't fit, the row scrolls
  sideways.
- No more dark box over the moon when a section is open, and the details panel is fully solid so
  nothing shows through it. Tapping the moon around the panel still closes it.
- The Moon lover buttons moved above the night slider, with "Back to tonight" below the slider.
  The details panel covers only the moon and its stats, so the slider stays usable while a
  section is open.

## 1.2.9
- The Moon lover buttons are slimmer: one line each, with a small symbol, the headline and a
  chevron. The open one lights up and its chevron flips, so you can see what's open.
- Details now slide up over the moon from just above the buttons, instead of pushing the page
  down. The page stays the same length, so scrolling never changes. Tap the button again or the
  dimmed moon to close.

## 1.2.8
- Moon lover is compact now: a row of four buttons under the moon's timeline (Moon, Energy, Sign,
  Wheel), each showing its headline, like "Cold" or "Aquarius". Tap one to open its details
  underneath; the moon shrinks a little to make room and grows back when you close it. Same in
  Moon mode and the moon view.
- The stacked lore cards, the tabs and the Hide details button are gone; the row replaces them.

## 1.2.7
- Snow looks more like real falling snow: mostly small soft flakes at different depths, with
  small snow crystals turning as they fall close up, instead of a few big crystals. Heavier
  snowfall shows a lot more of them.
- First release built and published automatically from GitHub.

## 1.2.6
- How hard it's raining or snowing now sets how much falls on screen: a few drops in light
  drizzle, a dense downpour in heavy rain, and the same for snow. It uses the 15-minute nowcast
  when there is one, otherwise the hourly forecast. The day view uses that day's typical rate.

## 1.2.5
- Back to the textured, pseudo-realistic cloud field on cloudy, rainy and snowy skies.
- The separate drifting cloud lumps are gone. Clouds now drift as continuous layers (a far one and
  a near one, scrolling at different speeds with the wind) textured and lit like the cloud field,
  so the sky moves as one seamless whole, the way other weather apps do it.
- The sun on cloudy skies shines through the gaps and thin cloud and lights the clouds near it.

## 1.2.4
- Moon mode with Moon lover now has the **Hide details** button too, at the top right above the
  moon. It shares its setting with the moon view.
- Cloudy, rainy and snowy skies: the cloud deck is now built from the same soft clouds that drift
  across the sky, instead of a textured noise layer, so the sky is one art style. It's also
  cheaper to paint.
- Cloudy and foggy skies: the sun is painted under the clouds instead of pasted on top of them.
  It peeks through the gaps and disappears behind the clouds. Clear and partly cloudy skies keep
  the animated sun.

## 1.2.3
- The moon now looks right in daylight: the unlit part disappears into the blue sky, there's no
  dark backing or earthshine, and the lit part is pale and slightly see-through with its inner
  edge fading into the sky, like the daytime moon outside. It blends smoothly through twilight
  using the sun's real position. Applies in Moon mode and the Moon card; the moon view keeps its
  night sky.
- Moon mode has its own clear sky behind the moon and the moon lore: the real time of day (blue
  by day, stars at night) but with no sun and no clouds, so nothing shows behind or through the
  moon. It cross-fades to the real weather sky as you scroll down to the weather, and the lore
  cards are frosted against it.

## 1.2.2
- Moon view: the tap-to-enlarge full-screen moon is gone. Instead, with Moon lover on, a small
  **Hide details** button (top right) collapses just the lore tabs; the moon, stats and timeline
  stay, and the moon grows into the space. Remembered between visits. The button has a tiny moon
  in tonight's phase that turns when tapped, a rolling Show/Hide label, a flipping chevron, and a
  soft glow while the details are hidden.
- Moon mode: the Moon card is back on the weather page. Tapping it glides you up to the moon at
  the top.
- The moon is drawn from three fixed texture sizes and scaled, so it can grow or shrink smoothly
  without re-rendering on every frame.

## 1.2.1
- Tap the **Moon card** on the weather page (with Moon mode off) to open a moon view: a starry
  sky, the moon with its stats and timeline, all on one screen with no scrolling.
- **Moon lover** is now its own switch. In the moon view, its lore shows as tabs (This moon ·
  Energy · Sign · Wheel); in Moon mode it's stacked under the moon as before.
- In the moon view, **tap the moon** to enlarge it: it glides to the centre while everything else
  fades away. Tap anywhere to bring the details back.

## 1.2.0
- **Moon lover** setting (with Moon mode): this moon's traditional name with Blue moon,
  Supermoon and Micromoon badges, its crystal, herb and colour; what the phase is good for and a
  ritual to try; the moon's sign; and the next Wheel of the Year festival with ideas. Folk
  tradition only, no gods. Follows the night picked on the timeline. Southern hemisphere gets its
  own seasons.
- Moon phase times (timeline marks, "full on…") are now exact to the minute instead of a 3-hour step.

## 1.1.3
- Radar loads cleanly: frames load newest first, a few at a time. The newest frame shows straight
  away, with a "Loading frames" count, and the animation starts once frames are in.
- Satellite and infrared no longer miss chunks: they use NASA's latest available ready-made tiles,
  the satellite base is the gap-free Blue Marble, and missing tiles are retried.
- Radar opens slightly zoomed out, so it loads faster.

## 1.1.2
- Scroll hitches: the main page now builds every card up front instead of as each one scrolls
  into view.
- Widget picker previews fixed ("Can't load widget"): the preview layouts used a view type that
  home-screen widgets don't allow. Guarded by a test now.
- Widget settings (and new forecasts) now apply straight away: widgets track a revision number
  in Glance state so Glance knows to redraw them.

## 1.1.1
- Another performance pass: removed the full-screen grain pass (dither is now added once when the
  sky is painted), and the night-sky moon lookup no longer allocates every frame.
- Hand-editable settings gathered and marked `HAND-TUNING` (sky scene table, sky colours, cloud
  cover, radar settings). Every source file has a header comment.
- New `docs/` wiki: architecture, rendering, performance log, customizing, data sources, widgets,
  building and testing.

## 1.1.0
- Widgets fixed in release builds (R8 was stripping Glance's layout fields: "Can't load widget").
- New 2×2 **Weather summary** widget.
- Smoother on 120 Hz phones: no 60 fps sky cap; the status-bar fade no longer uses an off-screen pass.

## 1.0.9
- Moon timeline slider: tonight to a month ahead, each night's moon, main phases with dates.
- Clean start-up: the first frame waits for cached weather and skies. No pop-in; skies cross-fade.

## 1.0.8
- Moon-mode scrolling lands in one motion; the timeline no longer catches vertical swipes.
- Big drawing optimisations (hourly chart, icons, sun, moon).

## 1.0.7
- Real six-armed snowflakes. Radar map loading fixes. Moon page frame on scroll fixed.

## 1.0.6
- Radar base map switched to NASA Black Marble (CARTO now needs a key). Map capped at zoom 7.99 for
  RainViewer's free tier.
- Settings status bar matches the page. Moon fades cleanly on scroll.

## 1.0.5
- Full-screen painted sky (no ground). Softer, painted-style moon.

## 1.0.4
- Redesign after current stock weather apps: left-aligned header, frosted cards, bottom bar,
  location pill. Moon rendered from a real lunar map (CC BY 4.0).
