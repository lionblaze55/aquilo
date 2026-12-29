# Testing

The tests tell you when something broke, also in parts you didn't think of. They run on your computer
without a phone and never use the internet.

## Run them

| Command | What it does |
|---|---|
| `./gradlew testDebugUnitTest lintDebug` | Everything. Do this before you push |
| `./gradlew testDebugUnitTest --tests '*AppTest*'` | One file |
| `./gradlew testDebugUnitTest -PupdateScreens` | Saves the way screens look now as the right way |

In Android Studio you can also click the green arrow next to a test.

They need about 4 GB of free memory. If Gradle stops with "daemon disappeared", close other programs, run
`./gradlew --stop` and try again.

## When a picture test fails

The tests draw every screen and compare it with a saved picture. When one is different:

1. Open the picture that the message names. It's in `app/build/screens/` and ends in `CHANGED.png`. Before
   is on the left, now is on the right and the differences are outlined in red.
2. **You meant to change that:** save it with `-PupdateScreens`. Look at every picture git shows as
   changed, then commit them with your code.
3. **You didn't:** you've found a mistake. Fix the code.

Never save new pictures only to make the test pass.

## What's tested

| File | What it checks |
|---|---|
| `AppTest.kt` | Uses the app like a person: finds a city, opens every screen and goes back |
| `ScreenshotTest.kt` | How every screen looks |
| `WidgetRenderTest.kt` | How every widget looks, and that their previews load |
| `DetailPagesTest.kt` | Pages with gaps in the forecast |
| `SettingsTest.kt` | Every setting is saved and has a row |
| `NamesTest.kt` | Names that must never change |
| `DocsTest.kt` | This wiki matches the code |
| `RadarTest.kt` | The map, with a slow and unreliable server |
| `RefreshSpeedTest.kt` | Slow services don't hold up the forecast |
| `DailyScheduleTest.kt` | The daily notification comes at the right time |
| `WeatherAlertsTest.kt` | Warnings are read, kept and dropped at the right time |
| `VisibilityFallbackTest.kt` | Missing visibility is filled in |
| `CurrentNowTest.kt`, `TodayAheadTest.kt` | What "now" and "today" mean |
| `ConditionsTest.kt` | One icon for a whole day tells the truth |
| `UnitsTest.kt`, `AstronomyTest.kt`, `MoonLoreTest.kt` | The sums |
| `AppUpdaterTest.kt` | Comparing versions |

These help the others:

| File | What it's for |
|---|---|
| `Fixture.kt` | Made-up weather, and a clock that stands still on 18 December 2026 |
| `FakeServices.kt` | Pretend weather services |
| `Screens.kt` | Compares pictures |

## Write one

Copy a small test like `UnitsTest.kt`. A good test for a bug fails before you fix it and passes after, so
write it first.

- For weather use `Fixture.bundle(63, true)`. The number is a weather code from `Conditions.kt`. 63 is
  rain.
- For the time use `Clock` in the code and the `StoppedClock` rule in the test. Then it gives the same
  answer tomorrow.
- For a new screen add a line to `ScreenshotTest.kt` and save its picture.

## What the tests can't see

Try these on a phone before a release:

- A widget from a **release** build. Those leave out code that looks unused, which has broken widgets
  before.
- Whether the sky and scrolling are smooth.
- Notifications, and the real weather services.
