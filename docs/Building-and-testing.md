# Building and testing

## Build

```
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug
```

Release builds are shrunk with R8. They're signed with the release key when the `AQUILO_KEYSTORE`
variables are set (as GitHub Actions does; see [Releasing](Releasing.md)), and with the debug key
otherwise, so a local build still installs.

## Screenshot tests (Robolectric)

```
./gradlew testDebugUnitTest
```

They render real screens to `app/build/screens/*.png`: home in several weathers and times of day
(the sky clock is pinned with `skyClockOverride`), cards, day view, locations, Moon mode and the
moon view (with Moon lover, a section open, long names and a large font), the sky grid, rain and
snow at different rates, and all widgets. `WidgetRenderTest` also inflates every widget picker
preview the way a launcher does. `MoonLoreTest` checks moon names and the Wheel of the Year against
known dates. The Gadgetbridge payload is written out for inspection.

The tests paint skies synchronously (`Landscape.synchronous = true`) so screenshots are
deterministic. If a local copy of Robolectric's Android jars exists in `/opt/robo`, the tests run
offline from it; otherwise Robolectric downloads them (that's what happens on GitHub Actions). See
`testOptions` in `app/build.gradle.kts`.

On GitHub, the **Build** workflow runs the build and every test on each push and pull request,
and uploads the screenshots as an artifact.

## Release-build gotchas

- **R8 and reflection.** Anything read by name at runtime needs a keep rule in
  `app/proguard-rules.pro` (Glance's protobuf, osmdroid, our widget and worker classes). Always
  try a release APK on a phone before publishing. Tests run unshrunk code.
- To check whether R8 removed something, look in `app/build/outputs/mapping/release/mapping.txt`,
  or run `dexdump` on the APK.
- **Widgets after an update.** A launcher keeps each widget's last layout, which points at the
  app's resources by number; a new version can renumber them. `AppUpdatedReceiver` redraws every
  widget when the app is updated (see [Widgets](Widgets.md)). Widget drawing errors are logged
  under the tag `AquiloWidget`.

## Code comments

Every class, object and function has a comment saying what it does, and each file starts with a
short summary. Values meant to be tuned by hand are marked `HAND-TUNING`; [Customizing](Customizing.md)
lists where they are. Keep both up to date when you change something.
