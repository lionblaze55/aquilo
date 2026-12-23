# Performance

Target: smooth at 60 and 120 Hz on mid-range and flagship phones, with a clean first frame.

## Rules

1. **Nothing allocates in a per-frame draw block.** Build `Brush`, `Path`, text layouts and
   bitmaps in `drawWithCache` or once in an `object`. Allocation every frame causes garbage
   collection pauses, which show up as periodic hitches even on fast phones.
2. **Paint once, stamp many times.** Anything that doesn't move gets rendered into a bitmap once
   (painted sky, icons, cloud layers and sprites, moon phases).
3. **Heavy work off the main thread.** JSON parsing and sky painting run on `Dispatchers.Default`.
4. **Build before the gesture, not during it.** Short pages are a plain scrolling `Column`, so
   nothing is composed mid-scroll. Use `LazyColumn` only for long or unbounded lists.
5. **Isolate what changes.** Things that redraw while their surroundings don't (the frosted glass,
   the hourly chart) get their own `graphicsLayer`, so only they are redrawn.
6. **Avoid off-screen buffers for fades.** Fading a big composable through an off-screen layer
   costs a full extra pass every frame. Use `CompositingStrategy.ModulateAlpha`, or a gradient on
   top, instead.
7. **Don't cap animation below the screen's refresh rate.** On 120 Hz screens a 60 fps cap
   judders against scrolling.
8. **Nothing should pop in.** Prepare it before the first frame, or cross-fade it in.

## How to check

- Developer options → *Profile HWUI rendering* → *On screen as bars*. Green line = 16 ms; at 120 Hz
  aim for half of it.
- Android Studio → *Profiler* → CPU (system trace) while scrolling or swiping, and look for long
  frames.
- Look for `GC` lines in logcat while animating. There should be almost none.

## Optimisation log

Newest first. Add a line whenever you make something faster.

| Version | Change | Why |
|---|---|---|
| 1.2.13 | Day details cards are frosted, with the sun's glow baked into the blurred copy | No extra pass: the glow is painted once per sky, while the copy is made |
| 1.2.12 | Cloud layer copies placed edge to edge instead of overlapping by a pixel | Not a speed-up, but the overlap was drawn twice and showed as a line |
| 1.2.6 | Raindrop and snowflake counts follow the real rate on a log scale, capped (480 drops) | Heavy rain stays affordable while light rain stays sparse |
| 1.2.5 | Drifting clouds are two pre-made layers stamped twice each per frame, not many separate cloud sprites | Fewer draw calls, and no per-cloud colour filters |
| 1.2.4 | Moon mode's clear sky stops the real sky animating underneath while it fully covers it | Two full-screen skies at once only while they cross-fade |
| 1.2.2 | Moon drawn from three fixed texture sizes (128/256/512) and scaled to fit | When the moon grows or shrinks with the layout, any in-between size meant a new CPU render every frame |
| 1.1.3 | Radar frames preloaded newest first, 3 at a time; animation starts when they're in and skips unloaded frames | Needed several loops before frames filled in; 13 frames × 3 downloads at once could get throttled |
| 1.4.2 | One tile loader with 6 workers replaced 13 osmdroid providers, one per radar frame; tiles without rain take no memory | Each provider had its own threads, a cache too small for a full screen, and no redraw when a tile arrived |
| 1.1.3 | Radar opens at zoom 6.6 instead of 7 | About a quarter as many tiles to load per layer |
| 1.1.3 | Live satellite via ready-made "latest" tiles (WMTS) instead of rendered WMS requests | Faster, cached by NASA's CDN, and no 404 holes |
| 1.1.2 | Main page is a plain scrolling `Column`, not a `LazyColumn`; every card is built up front | A `LazyColumn` builds each card as it scrolls into view; heavy cards (detail tiles) dropped a frame as they appeared |
| 1.1.2 | Sunrise card draws in its final state (no intro sweep) | With cards built up front, the sweep would only play off-screen |
| 1.1.2 | Shooting star position from a hash, not a new `Random` each frame | Last per-frame allocation in the sky loop |
| 1.1.1 | Removed the full-screen grain pass; dither is added once when the sky is painted | Saved one full-screen pass per frame (~2.6 M pixels at 120 Hz) |
| 1.1.1 | Moon image cache keyed by a number instead of a string | It's looked up every frame at night; strings allocated each time |
| 1.1.0 | Sky animates every frame (no 60 fps cap) | The cap juddered against 120 Hz scrolling and could skip frames (S21 report) |
| 1.1.0 | Status-bar fade is a gradient overlay instead of masking the list off-screen | The mask forced a full-screen off-screen pass on every scroll frame |
| 1.0.9 | First frame held until cached weather and skies are ready (max 0.8 s) | The app was visibly assembling itself: empty → cards → sky |
| 1.0.9 | Skies painted at a fixed size during start-up; frosted glass read directly | Painted skies and glass appeared one frame late |
| 1.0.9 | Hourly chart's draw-in animation removed | Read as "glitching into place" |
| 1.0.9 | Missing skies cross-fade in from a matching gradient | No pop when opening a day or as the light changes |
| 1.0.8 | Hourly chart: text, icons and curve built once (`drawWithCache`); own layer | It re-measured ~70 labels on every redraw |
| 1.0.8 | `IconCache`: icons rendered to bitmaps once | Icons were redrawn from vector paths every frame |
| 1.0.8 | Sun, moon glow and star halos built once per size | New gradients and paths every frame caused garbage-collection hitches |
| 1.0.8 | Moon renders at 256 px while sweeping, 512 px when it stops | Re-lighting a big moon every frame was the main Moon mode cost |
| 1.0.8 | Moon-mode fling lands in one motion | The old "fling, then snap" gave a double bounce |
| 1.0.6 | Moon sphere and texture lookup computed once per size | Previously the whole moon was rebuilt for every phase step |
| 1.0.6 | Frosted glass in its own small layer | Scrolling re-recorded every card's text and charts |
| 1.0.6 | Sky painted at a third of the screen resolution | Soft anyway; ~9× fewer pixels to paint |
| 1.0.5 | Painted sky cached per weather and light level; LRU cache | Avoid repainting on every recomposition |
