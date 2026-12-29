# How it works

You don't need this page to make a change. It's for when you want to know why something happens.

## From the internet to the screen

```
services/  →  WeatherRepository  →  MainViewModel  →  screens
download      keeps the last         holds what's      draw it
and read      answer on the phone    on screen
```

1. Each file in `data/services/` knows one service: its address and how to read the answer.
2. `WeatherRepository` asks them and puts the answers together in a `WeatherBundle`. That's
   everything we know about the weather at one place. It also saves the answers, so the app opens
   with the last forecast before it has a connection.
3. `MainViewModel` keeps a bundle for every place and refreshes old ones.
4. The screens in `ui/` get a bundle and draw it. They never download anything.

Widgets, notifications and watches use the same saved answers. `work/` keeps them fresh in the
background.

Settings and places work the same way. `SettingsStore` and `PlaceStore` save them, and everything
else reads them from `AquiloApp.settings` and `AquiloApp.places`.

## Refreshing

The forecast shows the moment it arrives. Nothing else may hold it up:

- The phone's location can take 12 seconds to find, so the last known place refreshes first.
- Air quality, warnings and missing visibility are asked for at the same time as the forecast and
  added when they arrive.
- If air quality or warnings fail, the last ones stay for a while. A bad connection shouldn't make a
  storm warning disappear.

`RefreshSpeedTest` checks this with slow and failing services.

## Today

Open-Meteo gives every day a weather code, but it's for the worst hour, so an hour of snow at night would
make a rainy day a snow day. We work it out from the hours instead, in `Conditions.representative()`. Each
day has three: `code` for the daytime, `nightCode` for the night and `allDayCode` for places with room for
one icon. Weather codes have none for rain and snow together, so `Conditions` has two of its own.
`ConditionsTest.kt` has an example for every rule.

The high, low and icon for today are for the whole day, everywhere in the app. Sentences only look
ahead, so nothing talks about weather that already happened. `todayAhead()` in `data/Models.kt` works
out what's left of today.

## Missing values

Forecasts have gaps. A missing number is `NaN`, a missing chance of rain is -1 and missing humidity
is 0. Never show one of those. Each tile says in `hasValue()` which hours it can use, and
`DetailPagesTest` tries every page with a forecast full of gaps.

## Time

Use `Clock` for the current time and the place's own time zone (`WeatherBundle.zone`) for showing it.
Someone in New York can look at the weather in Tokyo. Tests stop `Clock` so pictures come out the
same every day.

## The main screen

All places share one sky (`ui/home/SharedSky.kt`). When you swipe, the pages move and the sky fades.
Cards look like frosted glass because each one draws a blurred copy of the sky behind it.

The main screen is closed while another one is open. `AppRoot.kt` keeps how far it was scrolled, so going
back shows the same part again.

In Moon mode the page starts with the moon. `ui/home/PageScroll.kt` has everything that happens
while it scrolls away.

## Background work

`work/Scheduler.kt` plans the jobs and `work/Workers.kt` has what they do. Android starts the app
just to run a job, so planning must leave jobs that are already waiting alone. The morning forecast
once got pushed to the next day that way, every day. `DailyScheduleTest` checks it.

Settings use Android's own settings screens instead of our own, so they look like the rest of the
phone. Android calls that part "deprecated" but it still works on every version.
