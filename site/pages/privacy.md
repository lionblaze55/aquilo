# Privacy

Aquilo has no account and no analytics. It shows no ads and sends no crash reports. Nothing about
you is sent to the people who make it because there's nowhere for it to go.

## What leaves your phone

To show the weather Aquilo asks these services about a place. Each request holds the place's
coordinates and nothing that identifies you. The update check is the one request with no place
in it.

| Service | What it's asked for |
|---|---|
| [Open-Meteo](https://open-meteo.com/en/terms) | Forecasts, air quality, pollen and city search |
| [US National Weather Service](https://www.weather.gov/) | Severe weather alerts for US places |
| [OpenStreetMap Nominatim](https://osmfoundation.org/wiki/Privacy_Policy) | A place name for your GPS position when Android can't give one |
| [RainViewer](https://www.rainviewer.com/) and [NASA GIBS](https://earthdata.nasa.gov/gibs) | Radar and satellite map tiles when you open the map |
| [GitHub](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) | The latest Aquilo version when the app opens, at most every 6 hours. You can turn this off in Settings |

These services see your IP address when your phone connects, like any website does. Their own
privacy policies apply.

## Location

If you allow it, Aquilo reads your location to show the weather where you are. It's only used for
that request. It stays on your phone as your "current location" place.

## On your phone

Your places, settings and last forecast are kept in the app's private storage. Uninstalling
Aquilo removes them. **Export settings** in the menu writes a file that you choose.

If backup is on in your phone's own settings, Android includes Aquilo's data like it does for most apps.
That copy goes to your Google account. You can turn it off in your phone's backup settings.

## Gadgetbridge

If Gadgetbridge is installed and the option is on, Aquilo hands it the forecast on your phone.
Nothing goes over the internet for this.
