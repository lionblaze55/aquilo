# Rendering

How Aquilo draws its skies, the moon, icons and charts, and where to change each part.

## The sky (`ui/WeatherBackground.kt`)

The sky is two layers.

1. **The painted sky (`Landscape`).** A gradient lit by the real sun altitude, a glow near the
   horizon, and on cloudy, rainy and snowy skies a textured, pseudo-realistic cloud field built from
   value noise and lit from above. It's painted on a background thread at a fixed 360×800 and
   scaled to the screen: the sky is soft, so that looks the same as painting at full size and is
   about 9× cheaper. A tiny random dither is added while painting to stop colour banding. Each sky
   is cached by weather, light level and sun position, together with a small blurred copy for the
   frosted cards.
2. **The live layer.** Drawn every frame on top of the painted sky:
   - **Clouds:** two layers (`SkyArt.cloudLayer()`), a far one of small clouds and a near one of
     bigger clouds. Each is a strip two screens wide that repeats seamlessly and scrolls with the
     wind at its own speed, so the clouds move as one sky with some depth. They use the same noise
     and lighting as the painted cloud field, so still and moving clouds are one style. The copies
     of a strip are placed edge to edge with both edges rounded the same way; overlapping them by
     even one pixel shows as a thin bright line.
   - **The sun** (bloom, glow, slowly turning rays, core), on clear and partly cloudy skies.
   - **The moon and stars** at night, with the odd shooting star.
   - **Rain, snow, fog and lightning.**

The colours come from `skyPalette()` in `ui/Theme.kt`, which blends keyframes by sun altitude
(night, blue hour, dusk, golden hour, day) and greys them for the weather.

**What each weather shows** (cloud layers, rain, snow, fog, lightning) is the `scene()` table;
search for `HAND-TUNING`. **How cloudy the painted sky is** is `Landscape.cover()`.

Sprites (the cloud layers, the soft dot used for snow and star glints, the snow crystals, fog and
the raindrop streak) are made once in `SkyArt`. Gradients and shapes that depend only on size or
light level (the sun, the moon's glow, the status-bar shade) are built in `drawWithCache`, so the
per-frame draw only stamps them.

When a sky isn't painted yet (a day you've just opened, say), a matching plain gradient shows and
the painted one cross-fades in over 450 ms.

### The sun on cloudy skies

On cloudy and foggy skies (`bakedSun()` in `Landscape`) the sun is painted into the sky bitmap
before the cloud field is blended over it: a disc and a soft glow. It shows through gaps and thin
cloud, lights the clouds near it a little, and disappears behind thick cloud. The animated sun
(`SunArt`) is only drawn on clear and partly cloudy skies, where the cloud layers pass in front of
it.

### Rain and snow amount

`WeatherBackground(precipRate = …)` takes how hard it's raining or snowing, in mm/h of water
(`WeatherBundle.precipRateNow()`: the latest 15-minute nowcast × 4, or this hour's forecast).
`dropsFor()` and `flakesFor()` turn that into a count on a log scale, so the step from dry to light
rain shows the biggest change and a downpour doesn't flood the GPU. From 7.6 mm/h the drops use the
heavy-rain look. With no rate, the weather type's default from `scene()` is used. The day details
screen uses that day's total spread over the hours it rains or snows.

**Snow** (`drawSnow()`) is mostly small soft specks at different depths, as falling snow looks
from a distance. The nearest flakes show a small real crystal shape, slowly turning, and the very
nearest are slightly out of focus.

### The sun behind cards

Cards are frosted: they draw the blurred copy of the painted sky, so anything drawn live on top of
the sky doesn't show through them. On clear and partly cloudy skies the sun is drawn live, so
`withSunGlow()` paints a soft, dim glow at its position into the copy before it's blurred. Behind a
card the sun reads as a faint glow instead of a bright disc under the text. On cloudy skies the sun
is already part of the painted sky, and the blur softens it the same way.

## Frosted cards (`GlassCard`, `ui/Components.kt`)

Each card draws the blurred sky exactly behind it (a small bitmap, scaled up), then a light tint.
The blurred part is in its own small layer, so scrolling only redraws that image, not the card's
text and charts. The main pages, the day details screen (cards and day buttons) and Moon mode's
lore panel all get their glass through `LocalGlass`.

## Moon mode's sky (`MoonSky()`, `ui/HomeScreen.kt`)

Behind the moon, Moon mode has its own sky: a `WeatherBackground` with `Sky.CLEAR` at the place's
real sun altitude, `sunShown = { 0f }` and `clouds = false`. So it's blue by day and starry at
night, with nothing behind or through the moon. It's laid over the real sky with alpha `nightK`:
1 while the moon is on screen, fading to 0 over the second half of the moon's scroll as the weather
comes up. `WeatherPage` reports `nightK` to `SharedSky` the same way it reports `progress`. While it
fully covers the real sky, the real sky stops animating.

## The moon (`ui/MoonRender.kt`)

A real lunar map (`assets/moon_map.jpg`, Solar System Scope, CC BY 4.0) is wrapped on a sphere and
lit for the phase with Lommel–Seeliger reflectance, which is how the real moon scatters light. The
look is softened to match the painted sky: gentle contrast, slight warmth, a soft terminator.

- The sphere geometry and texture lookup are built **once per size**. A new phase only re-runs the
  lighting, a few multiplications per pixel. Results are cached by phase and size.
- It's always rendered at one of three sizes (128, 256 or 512 px) and scaled to fit, so a moon that
  grows or shrinks with the layout never re-renders mid-animation. While the moon sweeps through
  the phases it uses the 256 px copy, then full detail when it stops.
- **Day and night.** `drawRealMoon(daylight = 0..1)` blends a night texture (dark backing,
  earthshine, warm halo) with a day texture (`MoonRender.disc(day = true)`). In the day texture the
  unlit side is fully transparent, the lit side is paler and cooler, and the terminator fades into
  transparency instead of darkening, so the moon sits in the blue as it does outside.
  `moonDaylight()` works out the blend from the sun's altitude (−6° to +3°).

## The moon screen (`ui/MoonHero.kt`)

`MoonHero` is the top of Moon mode and the whole of the moon view. In Moon mode it's as tall as
the window minus the navigation bar and the bottom bar, so the slider sits near the bottom and the
moon (up to 360 dp) takes the rest. Under the moon are its phase and stats, then with Moon lover a
frosted bar of four sections (`LoreChips`), then the 30-night timeline and "Back to tonight".
Opening a section slides its details up over the moon (`LoreSheet`) without moving anything, so
the page always scrolls the same. See [Architecture](Architecture.md#moon-mode).

## Icons (`ui/WeatherIconPainter.kt`)

Icons are vector drawings in code. `IconCache` (`ui/Components.kt`) turns each kind and size into a
bitmap once. Everything that draws icons repeatedly (lists, the hourly chart, widgets) uses those
bitmaps.

## Hourly chart (`ui/Cards.kt`)

The curve, all text layouts and the icon positions are built in `drawWithCache`, once per size and
data, and the draw block only stamps them. The chart has its own layer, so scrolling it sideways
just moves it.
