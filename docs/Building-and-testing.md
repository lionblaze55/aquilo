# Building and testing

## Build

```
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug
```

Release builds are shrunk with R8 and signed with the debug key so they can be sideloaded. For
store releases, use your own signing config.

## Screenshot tests (Robolectric)

```
./gradlew testDebugUnitTest
```

They render real screens to `app/build/screens/*.png`: home in several weathers and times of day
(the sky clock is pinned with `skyClockOverride`), cards, day view, locations, Moon mode, the sky
grid and all widgets. They also check the Gadgetbridge payload.

The tests paint skies synchronously (`Landscape.synchronous = true`) so screenshots are
deterministic. Robolectric is set to offline mode with its runtime jars in `/opt/robo`; see
`testOptions` in `app/build.gradle.kts`. Change that path for your own machine.

## Release-build gotchas

- **R8 and reflection.** Anything read by name at runtime needs a keep rule in
  `app/proguard-rules.pro` (Glance's protobuf, osmdroid, our widget and worker classes). Always
  try a release APK on a phone before publishing. Tests run unshrunk code.
- To check whether R8 removed something, look in `app/build/outputs/mapping/release/mapping.txt`,
  or run `dexdump` on the APK.
