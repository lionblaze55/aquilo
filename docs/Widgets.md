# Widgets

Built with Jetpack Glance in `widget/Widgets.kt`.

| Widget | Size | Class |
|---|---|---|
| Weather (small) | 1×1 | `MiniWidget`: icon and temperature, plus the place name when taller |
| Weather | 2×2 | `CompactWidget`: icon and temperature on top, place and high/low below |
| Weather summary | 2×2 | `SummaryWidget`: place, big temperature, condition and H/L at the bottom |
| Weather (slim) | 4×1 | `StripWidget` |
| Hourly forecast | 4×2 | `WideWidget` |
| Daily forecast | 4×2 | `DailyWidget` |
| Forecast | 4×4 | `ForecastWidget` |

Each widget can be set to a location, a background (weather colours, white, black, transparent)
and a transparency, in `WidgetConfigActivity`.

## Adding a widget

1. A class extending `BaseWidget` with a `Body(d: WidgetData)`.
2. A receiver line at the bottom of `Widgets.kt`.
3. `res/xml/widget_<name>.xml` (copy an existing one, then set sizes and preview).
4. `res/layout/widget_preview_<name>.xml` for the widget picker.
5. A `<string>` for its name and a `<receiver>` in `AndroidManifest.xml`.
6. Add it to the list in `WidgetUpdater.updateAll`, and to `WidgetRenderTest` (both the render and the preview test).

## Release builds

Glance stores layouts with protobuf-lite, which reads fields by name. **Keep the Glance rules in
`app/proguard-rules.pro`**, or R8 strips those fields and every widget shows "Can't load
widget" (fixed in 1.1.0). Debug builds and the tests don't shrink code, so they won't catch this.

## Gotchas (each one broke the widgets once)

- **Picker previews** (`res/layout/widget_preview_*.xml`) are shown through RemoteViews, which
  only allows certain views: `LinearLayout`, `FrameLayout`, `RelativeLayout`, `TextView`,
  `ImageView` and a few more. **A plain `<View>` makes the picker show "Can't load widget".** Use
  an empty `FrameLayout` as a spacer. `WidgetRenderTest.pickerPreviewsInflate` checks this (fixed in 1.1.2).
- **Settings or weather not updating.** Glance only redraws when Glance state it reads changes.
  `WidgetUpdater` bumps a revision number (`RevisionKey`) in each widget's state, and
  `BaseWidget` reads it. Always update widgets through `WidgetUpdater.updateAll` (fixed in 1.1.2).
- **R8:** see "Release builds" above. DataStore (where Glance keeps that state) needs the same
  kind of keep rule.

### "Can't load widget" right after an update

The launcher stores each widget as a layout that refers to the app's resources by number.
Installing a new version can renumber them, and the stored layout then fails to inflate until the
widget is redrawn. `AppUpdatedReceiver` listens for `MY_PACKAGE_REPLACED` and redraws every widget
at once, and `AquiloApp` does the same the first time a new version starts, in case the broadcast
was missed. If a widget still fails, `BaseWidget.onCompositionError` logs the reason under the tag
`AquiloWidget` (`adb logcat -s AquiloWidget`).

## Corners

On Android 12 and newer the background is drawn as a plain rectangle and tagged as the widget
background with `appWidgetBackground()`. Launchers look for that tag and round the widget with
their own radius, so the corners line up with the launcher's outline and with other widgets.
`cornerRadius(system_app_widget_background_radius)` is there for launchers that don't. Older
Android versions don't round widgets at all, so `backgroundBitmap()` bakes in 24dp corners there.
The picker previews follow the same rule through `drawable-v31/widget_preview_bg.xml`.

## Keeping widgets current

Phones often hold back background work to save battery, so widgets don't rely on downloads alone.

- `WeatherBundle.currentNow()` gives "now" for widgets and the status-bar notification. While the
  last download is under 45 minutes old it's the reported conditions. After that it's this hour
  from the stored hourly forecast, with the temperature eased towards the next hour.
- Every widget's `updatePeriodMillis` is 30 minutes. `AquiloWidgetReceiver.onUpdate` queues a
  `WidgetTickWorker`, which redraws the widgets and the notification, then calls
  `Scheduler.refreshIfStale` to queue a download if the forecast is older than the refresh
  interval. Don't call `goAsync()` in `onUpdate`: Glance's own `onUpdate` already took the
  broadcast's one async result, so a second call returns null and crashes.
- The ↻ time on a widget runs `RefreshCallback`. It shows "Updating…", downloads every place even
  if the forecast is fresh (`refreshEverything(force = true)`, given up after 25 seconds), then
  redraws.

## Tapping a widget

`BaseWidget.Frame` opens `MainActivity` with the widget's place in `EXTRA_PLACE`, and the app
switches to that page. Each intent gets its own address (`aquilo://place/<id>`), because Android
would otherwise treat the tap actions of two widgets as the same one and open the same place for
both.

