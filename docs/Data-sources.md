# Data sources

No API keys are used anywhere. Attributions are shown in the app (main-screen footer, radar
map, Settings › About) and listed in `THIRD_PARTY_NOTICES.md`.

| What | Source | Limits / terms |
|---|---|---|
| Forecast, current, hourly, daily, 15-min nowcast | Open-Meteo Forecast API | CC BY 4.0; free API is for non-commercial use |
| Air quality and pollen | Open-Meteo Air Quality (CAMS) | CC BY 4.0 |
| City search | Open-Meteo Geocoding (GeoNames) | CC BY 4.0 |
| Place names from GPS | Android Geocoder → OpenStreetMap Nominatim | ≤1 request/s, identifying User-Agent |
| US alerts | api.weather.gov | Public domain |
| Radar | RainViewer public API | Free tier: **zoom ≤ 7**, one colour scheme (Universal Blue, id 2), past ~2 h only. Credit "Weather data by RainViewer" with a link is required |
| Satellite (live) | NASA GIBS: GOES-East/West GeoColor; GOES and Himawari Band 13 infrared | Ready-made WMTS tiles with time `default` (= latest available), scaled up above the layer's tile limit. Images lag 30–45 min; no key |
| Satellite base | NASA GIBS: Blue Marble Next Generation | Static, gap-free; no key |
| Radar base map | NASA GIBS: VIIRS Black Marble | Up to zoom 8; no key |
| Moon surface | Solar System Scope 2k moon texture (bundled) | CC BY 4.0 |

## Things that broke and why (so they don't again)

- **CARTO basemaps now need a key** and return "API KEY REQUIRED" tiles. We switched the radar
  base map to NASA Black Marble (1.0.6).
- **RainViewer's free tier** (since 1 Jan 2026) returns a "Zoom Level Not Supported" tile above
  zoom 7, and dropped nowcast and satellite. The map is capped at 7.99 (`MAX_ZOOM`).
- **Satellite holes (1.1.3).** Two causes. Asking GIBS for the current clock time returns 404 for
  30–45 minutes after each scan, so we ask for `default` (latest available) instead. The daily
  VIIRS image has black wedges between orbits, so the base is now Blue Marble. Failed tiles
  are tried again by `TileStore`.
- **Radar slow to start (1.1.3).** All 13 frames used to download at once while the animation was
  already cycling. Now the frame on screen loads first and the animation starts once they're all in,
  or after 12 seconds if most are (`AUTOPLAY_WAIT_MS`).
- **Holes until the map was touched (1.4.2).** osmdroid only redraws the map for its own base
  layer's tiles, not for extra layers. Aquilo now loads and draws the tiles itself (`ui/MapTiles.kt`).

## Visibility from GFS

Some forecast models don't provide visibility. When a forecast comes back without any,
`WeatherRepository.fetch` makes one more small request for visibility alone from GFS
(`Api.visibilityUrl`), which covers the whole world, and `Api.mergeVisibility` fills the
missing hours and the current value. Hours the main forecast already has are kept.

