# How widgets work

This page is about the code. For using them see [Widgets](Home-screen-widgets.md).

The widgets are in `widget/`, made with Jetpack Glance. [Recipes](Recipes.md#add-a-widget) has the
steps for adding one.

| File | What's in it |
|---|---|
| `Widgets.kt` | the seven widgets, one short class each |
| `WidgetParts.kt` | the rows, colours and background they share |
| `BaseWidget.kt` | loads the data and opens the app when tapped |
| `WidgetUpdater.kt` | redraws them |
| `WidgetSettings.kt` | what someone chose for a widget |
| `WidgetConfigActivity.kt` | the screen where they choose it |

## Traps

Each of these broke the widgets once.

- **They work in a debug build but not in a release.** Release builds remove code that looks unused.
  Glance needs some of it, so keep the rules in `app/proguard-rules.pro`. Always try a widget in a
  release build before publishing.
- **The widget picker says "Can't load widget".** The previews in `res/layout/` can only use a few
  kinds of views. A plain `<View>` isn't one of them. Use an empty `FrameLayout` for space.
- **A widget doesn't change.** Glance only redraws when its own data changes. Always redraw with
  `WidgetUpdater.updateAll()`, which takes care of that.
- **"Can't load widget" after an update.** The launcher keeps an old layout that no longer fits the
  new version. `AppUpdatedReceiver` redraws every widget right after an update.
- **A crash in the background.** Don't call `goAsync()` in a widget receiver. Glance already did, and
  a second call crashes.
- **All widgets open the same city.** Android mixes up tap actions that look alike, so each one needs
  an address of its own. See `BaseWidget.Frame()`.

## Staying up to date

Phones hold back background work to save battery. So every half hour a widget redraws from the saved
forecast, which moves it on to the current hour without a download. `currentNow()` in
`data/Models.kt` works out "now". If the forecast is old, a download is planned too. Tapping ↻
downloads straight away.

## Corners

On Android 12 and newer the launcher rounds the corners, so they match its own outline. We only mark
which part is the background. Older versions don't do that, so we draw the corners ourselves.
