# Privacy

Aquilo has no account, no analytics, no ads and no crash reporting. It doesn't send anything about
you to the people who make it, because there's nowhere for it to go.

## What leaves your phone

To show the weather, Aquilo asks these services for data about a place. Each request contains
the place's coordinates and nothing that identifies you.

| Service | What it's asked for |
|---|---|
| [Open-Meteo](https://open-meteo.com/en/terms) | Forecasts, air quality, pollen, city search |
| [US National Weather Service](https://www.weather.gov/) | Severe weather alerts (US places only) |
| [OpenStreetMap Nominatim](https://osmfoundation.org/wiki/Privacy_Policy) | A place name for your GPS position, if Android can't provide one |
| [RainViewer](https://www.rainviewer.com/) and [NASA GIBS](https://earthdata.nasa.gov/gibs) | Radar and satellite map tiles, only when you open the map |

Like any website, these services see your IP address when your phone connects. Their own privacy
policies apply.

## Location

If you allow it, Aquilo reads your location to show the weather where you are. It's used for that
request and stored only on your phone, as your "current location" place.

## On your phone

Your places, settings and the last forecast are stored in the app's private storage. Uninstalling
Aquilo removes them. **Export settings** in the menu writes a file you choose; nothing is backed
up anywhere else.

## Gadgetbridge

If Gadgetbridge is installed and the option is on, Aquilo hands the forecast to it on your phone.
Nothing is sent over the internet for this.
