# Start here

This page takes you from nothing to a change you can see. You don't need to know the whole app.

You do need some Kotlin, and some Compose, which is what the screens are made with. If those are new to
you, Google's free [Android Basics](https://developer.android.com/kotlin/androidbasics) course teaches
both. The first three units are enough for most changes here.

## Get it running

1. Install the newest [Android Studio](https://developer.android.com/studio). An old one can't open the
   project.
2. Get the code: `git clone https://github.com/lionblaze55/aquilo.git`
3. Open the folder in Android Studio and wait for it to finish syncing.
4. Plug in a phone with USB debugging on, or start an emulator, and press Run.

Your build is called Aquilo test and has a place of its own, so it can sit next to the real app.

You can also work without Android Studio. Install JDK 17 or newer and the Android SDK, then run
`./gradlew assembleDebug`. The app ends up in `app/build/outputs/apk/debug/`.

## Find your way around

The code is in `app/src/main/java/io/github/lionblaze55/aquilo/`. Every file starts with a comment
that says what it's for.

```
data/            what the weather is
  services/      one file for each service we download from
settings/        the settings screen
ui/              what you see
  app/           which screen is open
  home/          the main screen, with one page for each place
  cards/         the cards on that page
  tiles/         the small tiles and the page behind each one
  day/           the page for one day
  moon/          the big moon
  radar/         the map
  sky/           the moving sky. You can leave this alone
widget/          home screen widgets
work/            background jobs and notifications
```

The tests are in `app/src/test/`.

To find where something on screen comes from, search the code for the words you see. The
[File guide](File-guide.md) says what every single file does.

## Make a change

Try this one. It shows you the whole routine.

1. Open `ui/tiles/HumidityTile.kt` and change the text in `about`.
2. Run the checks: `./gradlew testDebugUnitTest lintDebug`. The first time takes a while.
3. The test for the humidity page fails, because the page looks different now. Open the picture it
   names, in `app/build/screens/`. It has the old look on the left and the new one on the right with
   the differences in red.
4. That's the change you wanted, so save the new look:
   `./gradlew testDebugUnitTest -PupdateScreens`
5. Undo it all with `git checkout .` when you're done looking.

If a picture changed that you didn't expect, you've found a mistake before anyone else did.
[Testing](Testing.md) has the rest.

## Send it in

1. Make a branch: `git checkout -b better-humidity-text`
2. Commit, push it and open a pull request on GitHub.
3. GitHub runs the same checks. When they pass it can be merged.

Keep changes small. One thing for each pull request is easiest to check and to undo.

## House rules

- Say what a function does in a comment above it. If something looks odd, say why.
- No personal keys, passwords or signing files in the code.
- Text in the app is short and plain.
- When you change what people see, change its page in this wiki too. It's in `docs/`.
- Don't rename things that phones remember: background jobs, widgets and setting keys. `NamesTest`
  and `SettingsTest` watch over them.

Next: [Recipes](Recipes.md) has steps for the most common jobs.
