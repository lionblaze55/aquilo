# The sky

The sky and the moon are drawn in code, in `ui/sky/`. It's the hardest part of the app to read. It's
also finished and nothing else depends on how it works inside. You can use it and change how it looks
without touching the drawing code.

## Using it

- `WeatherBackground(...)` draws the sky for a kind of weather. Its comment explains each option.
- `skyPalette(...)` gives the colours for a kind of weather and height of the sun.
- `drawRealMoon(...)` draws the moon.

## Changing how it looks

Two tables cover most wishes:

- `SkyColors.kt`: the colours from night to noon, and how grey each kind of weather makes them.
- `Scene.kt`: how much cloud, rain, snow and fog each kind of weather gets.

Run the tests afterwards and look at `14_skies.png` in `app/build/screens/`. It shows many skies
at once.

## How it's drawn

There are two layers.

1. **A painting** (`Landscape.kt`): the colours, the glow at the horizon and thick cloud. It's made
   once for each kind of weather and height of the sun, away from the main thread, and kept. A
   blurred copy is made for the frosted cards.
2. **Everything that moves** (`WeatherBackground.kt`), drawn over it on every frame: clouds, sun,
   moon, stars, rain, snow, fog and lightning. `SkyArt.kt` has the pictures they're made of.

`Landscape.paint()` reads as a list of steps: the plain sky, the glow, the sun, the cloud and the fog.
Each step has a small class above it. `SunPlace` in `SunArt.kt` decides where the sun goes, and everything
asks it, so the moving sun and the painted one can't end up in different spots.

The moon (`MoonRender.kt`) is a real map of the moon wrapped around a ball and lit for tonight's
phase.

## Keeping it fast

A phone draws up to 120 frames a second, so each one has about 8 milliseconds. These rules keep the
whole app smooth:

- Don't create objects while drawing a frame. Build brushes, paths and text in `drawWithCache`. This
  matters most. Breaking it shows up as small regular stutters.
- Draw things that don't change into a picture once, then reuse the picture.
- Do slow work on `Dispatchers.Default`, away from the main thread.
- Give things that redraw on their own a `graphicsLayer`, so the rest doesn't redraw with them.
- Don't fade big things with an ordinary `alpha`. Use `CompositingStrategy.ModulateAlpha`, or lay a
  gradient over them.

To check, turn on "Profile HWUI rendering" in the phone's developer options and scroll around. The
bars should stay well below the green line. [Performance](Performance.md) lists what we've already
done.
