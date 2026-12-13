# Third-party notices

## Code

### SunCalc
Aquilo's sun and moon calculations (`data/Astronomy.kt`) are adapted from SunCalc,
https://github.com/mourner/suncalc

```
Copyright (c) 2026, Volodymyr Agafonkin
All rights reserved.

Redistribution and use in source and binary forms, with or without modification, are
permitted provided that the following conditions are met:

   1. Redistributions of source code must retain the above copyright notice, this list of
      conditions and the following disclaimer.

   2. Redistributions in binary form must reproduce the above copyright notice, this list
      of conditions and the following disclaimer in the documentation and/or other materials
      provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY
EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF
MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE
COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION)
HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR
TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

### Libraries (Apache License 2.0)
AndroidX (Core, Activity, Lifecycle, Compose, Material 3, Glance, WorkManager), Kotlin coroutines and
osmdroid are used under the Apache License, Version 2.0: https://www.apache.org/licenses/LICENSE-2.0

Material Symbols icons from `androidx.compose.material:material-icons-core` are Apache 2.0.

All weather icons, the app icon, the painted skies (generated in code) and the widget
preview art were made for Aquilo and are not taken from other apps.

### Moon surface map
`app/src/main/assets/moon_map.jpg` is the 2k Moon texture by Solar System Scope
(https://www.solarsystemscope.com/textures/), licensed under Creative Commons Attribution 4.0
International (https://creativecommons.org/licenses/by/4.0/). It was re-compressed as JPEG;
it is otherwise unmodified. Aquilo wraps it on a sphere and lights it for the current phase.

## Data and services

- **Open-Meteo**: weather, air quality and geocoding data under CC BY 4.0. The free API is intended
  for non-commercial use: https://open-meteo.com/en/terms
- **National Weather Service** (api.weather.gov): public-domain US government data.
- **RainViewer**: radar tiles (free tier: zoom 7 and below). Attribution ("Weather data by RainViewer", linking to rainviewer.com) is required: https://www.rainviewer.com/api.html
- **NASA GIBS**: satellite imagery and the Black Marble base map. Attribution is requested: https://earthdata.nasa.gov/gibs
- **OpenStreetMap Nominatim**: reverse geocoding fallback, used within the Nominatim usage policy:
  https://operations.osmfoundation.org/policies/nominatim/

## Interoperability
The Gadgetbridge weather broadcast follows Gadgetbridge's documented WeatherSpec format. No
Gadgetbridge code is included.
