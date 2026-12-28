# Data sources

None of these need an API key.

| What | Source | Limits / terms |
|---|---|---|
| Forecast, current, hourly, daily, 15-min nowcast | [Open-Meteo](https://open-meteo.com/en/terms) Forecast API | CC BY 4.0; free API is for non-commercial use |
| Air quality and pollen | Open-Meteo Air Quality (CAMS) | CC BY 4.0 |
| City search | Open-Meteo Geocoding (GeoNames) | CC BY 4.0 |
| Place names from GPS | Android Geocoder → OpenStreetMap [Nominatim](https://operations.osmfoundation.org/policies/nominatim/) | ≤1 request/s, identifying User-Agent |
| US alerts | [api.weather.gov](https://www.weather.gov/documentation/services-web-api) | Public domain |
| Radar | [RainViewer](https://www.rainviewer.com/api.html) public API | Free tier: **zoom ≤ 7**, one colour scheme (Universal Blue, id 2), past ~2 h only. Credit "Weather data by RainViewer" with a link is required |
| Satellite (live) | NASA GIBS: GOES-East/West GeoColor; GOES and Himawari Band 13 infrared | Ready-made WMTS tiles with time `default` (= latest available), scaled up above the layer's tile limit. Images lag 30–45 min; no key |
| Satellite base | NASA GIBS: Blue Marble Next Generation | Static, gap-free; no key |
| Radar base map | NASA GIBS: VIIRS Black Marble | Up to zoom 8; no key |
| Moon surface | Solar System Scope 2k moon texture (bundled) | CC BY 4.0 |

If one of them stops working, see
[When a weather service stops working](Recipes.md#when-a-weather-service-stops-working).

## Rules to keep

- Open-Meteo is free for apps that don't make money. If Aquilo ever does, it needs a paid plan.
- The credits for Open-Meteo, RainViewer, NASA and the moon map have to stay visible in the app.
- Nominatim allows one request a second. We only ask for the name of the current location.
- Every request says it comes from Aquilo (`USER_AGENT` in `data/services/Http.kt`). Some services
  refuse apps that don't.

## Odd things about them

- **RainViewer's free pictures stop at zoom 7.** Closer than that it sends a picture that says "Zoom
  Level Not Supported", so the map doesn't go further.
- **NASA's satellite pictures are 30 to 45 minutes old.** Asking for the current time gives an error.
  Ask for `default`, which is the newest there is.
- **Some forecast models have no visibility.** We then ask Open-Meteo's GFS model for just that.
- **A missing value is `null`.** Android's `optString()` turns that into the word "null", which once
  kept old storm warnings on screen forever. Use `text()` and `number()` from `Http.kt`.
