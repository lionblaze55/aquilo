# Rendering

## The sky (`ui/WeatherBackground.kt`)

There are two layers:

1. **The painted sky (`Landscape`).** A soft gradient lit by the real sun altitude, a horizon
   glow, and, when it's cloudy, a pseudo-realistic cloud field built from value noise, lit from
   above. The drifting cloud layers (`SkyArt.cloudLayer()`) use the same noise and lighting, so the
   still and moving clouds are one style. It's painted on a
   background thread at a fixed 360×800 and scaled to the screen; the sky is soft, so this looks
   identical to painting at full size and is about 9× cheaper. A tiny random dither is added while
   painting to avoid colour banding. Results are cached per weather, light level and sun position,
   along with a small blurred copy used by the frosted cards.
2. **The live layer.** Drawn every frame on top: two cloud layers (far and near, each a strip two
   screens wide that repeats seamlessly and scrolls with the wind, so clouds move as one sky rather
   than as separate lumps), sun (bloom, glow,
   rays, core), moon, stars with the odd shooting star, rain, snow (mostly soft specks at different depths, with small real crystals close up), fog and lightning.

The colours come from `skyPalette()` in `ui/Theme.kt`, which blends keyframes by sun altitude
(night → blue hour → dusk → golden hour → day) and greys them for the weather.

**What each weather shows** is the `scene()` table (search `HAND-TUNING`). **How cloudy the
painted sky is** is `Landscape.cover()`.

Sprites (cloud layers, the soft dot used for snow and star glints, fog, raindrop streak) are pre-rendered once in `SkyArt`. Gradients
and shapes that depend only on size or light level (sun, moon glow, status-bar shade) are built in
`drawWithCache`, so the per-frame draw only stamps them.

When a sky isn't painted yet (for example, a day you just opened), a matching plain gradient
shows and the painted one cross-fades in over 450 ms.

## Frosted cards (`GlassCard`, `ui/Components.kt`)

Each card draws the blurred sky exactly behind it (a small bitmap, scaled up) and then a light
tint. The blurred part is in its own small layer, so scrolling redraws only that image, not the
card's text and charts.

## The moon (`ui/MoonRender.kt`)

A real lunar map (`assets/moon_map.jpg`, Solar System Scope, CC BY 4.0) is wrapped on a sphere
and lit for the phase, using Lommel–Seeliger reflectance (how the real moon scatters light). The
look is softened to match the painted art: gentle contrast, slight warmth, a soft terminator.

- The sphere geometry and texture lookup are built **once per size**. A new phase only re-runs the
  lighting, a few multiplications per pixel.
- Results are cached by phase and size.
- **Day and night looks.** `drawRealMoon(daylight = 0..1)` blends a night texture (dark backing,
  earthshine, warm halo) with a day texture (`MoonRender.disc(day = true)`). In the day texture the
  unlit side is fully transparent, the lit side is lifted and cooler, and the terminator fades into
  transparency instead of darkening, so the moon sits in the blue like it does outside. `moonDaylight()`
  works out the blend from the sun's altitude (−6° to +3°).
- **The Moon mode sky.** `MoonSky()` in `HomeScreen.kt` is a `WeatherBackground` with `Sky.CLEAR`
  at the place's real sun altitude, `sunShown = { 0f }` and `clouds = false`. It is laid over the
  real sky with alpha `nightK` (1 while the moon and lore are on screen, fading to 0 as the weather
  scrolls up; `WeatherPage` reports it to `SharedSky` like `progress`). While it fully covers the
  real sky, the real sky stops animating. Its frosted glass is passed down for the moon lover section cards.
- It's always drawn from one of three fixed sizes (128, 256 or 512 px) and scaled to fit, so a
  moon that grows or shrinks with the layout never re-renders mid-animation.
- While Moon mode's moon sweeps through the phases, it uses the 256 px copy, then full detail when it stops.

## Icons (`ui/WeatherIconPainter.kt`)

Icons are vector drawings in code. `IconCache` (`ui/Components.kt`) turns each kind and size into a
bitmap once. Everything that draws icons repeatedly (lists, the hourly chart, widgets) uses the
bitmaps.

## Hourly chart (`ui/Cards.kt`)

The curve, all text layouts and icon placements are built in `drawWithCache` (once per size and
data). The draw block only stamps them. The chart also has its own layer, so scrolling it sideways
just moves it.

### The sun on cloudy skies

On cloudy and foggy skies (`bakedSun()` in `Landscape`), the sun is painted into the sky bitmap
before the cloud field is blended over it: a disc plus a soft glow. It shows through the gaps and
thin cloud, lights the clouds near it, and disappears behind thick cloud. The animated `SunArt` is only drawn on clear and partly cloudy skies,
where the drifting cloud layers are drawn on top of it.

### Rain and snow amount

`WeatherBackground(precipRate = …)` takes the current rate in mm/h (`WeatherBundle.precipRateNow()`:
the latest 15-minute nowcast × 4, otherwise this hour's forecast). `dropsFor()` and `flakesFor()`
turn it into a count on a log scale, so going from dry to light rain shows the biggest change and
heavy rain doesn't flood the GPU. At 7.6 mm/h and up, drops use the heavy-rain look. With no rate
the weather type's default count from `scene()` is used.

### The sun behind cards

Cards are frosted: they draw a blurred copy of the painted sky (`Landscape.glass()`), so whatever is
drawn live on top of the sky doesn't show through them. On clear and partly cloudy skies the sun is
drawn live, so `withSunGlow()` paints a soft, dim glow at its position into the copy before it's
blurred. Behind a card the sun reads as a faint glow rather than a bright disc under the text. On
cloudy skies the sun is part of the painted sky already, so the blur softens it the same way.
