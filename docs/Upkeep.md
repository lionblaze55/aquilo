# Looking after Aquilo

What it takes to keep the app going for years. Most weeks that's nothing.

## When GitHub sends you something

- **An update for a library.** If the check is green, merge it. If it isn't, see
  [Update libraries](Recipes.md#update-libraries).
- **A failed run called Website.** Run it again from the Actions page. It usually was a hiccup.
- **A bug report.** Try to make it happen yourself first. Then
  [Fix a crash](Recipes.md#fix-a-crash) has the steps.

## Every few months

1. Merge the library updates that are waiting.
2. Open the app on a phone. Look at the radar, a warning if there is one, and a widget.
3. If you merged anything, [make a release](Releasing.md).

Don't let updates pile up for years. A lot of small steps are easier than one big one.

## Once a year

1. Update Android Studio.
2. Raise `targetSdk` in `app/build.gradle.kts` to the newest Android version. This changes how the app
   behaves, so do it by itself. Android's page on
   [behaviour changes](https://developer.android.com/about/versions) lists what to test.
3. Read the rules of the weather services again. The links are in [Data sources](Data-sources.md).
4. Check that you can still find the signing key and its password.

## What must not get lost

| What | Why | Where it is |
|---|---|---|
| The signing key and its password | Without it nobody can update the app. They'd have to uninstall it | With the maintainer. Keep two copies in different places. It's never in the code |
| The GitHub account | It holds the code, the releases and the website, and the app looks there for updates | Turn on two-factor sign-in and save the recovery codes |

There are no servers, no paid accounts and no API keys.

## Rules from Google

From 2027 Android starts to ask that the maker of every app is known to Google, also for apps that don't
come from Google Play. Phones may warn about apps from makers who aren't, or refuse them. You register
yourself, the app's name `io.github.lionblaze55.aquilo` and its signing key once. Google's
[developer verification page](https://developer.android.com/developer-verification) has the steps and
the dates.

## What could stop working

| What | What happens | What to do |
|---|---|---|
| A weather service | That part is empty. Without Open-Meteo there's no forecast | [When a weather service stops working](Recipes.md#when-a-weather-service-stops-working) |
| GitHub | No updates and no website. The app itself keeps working | Move the code somewhere else and change where `data/AppUpdater.kt` looks for updates |
| A library that's no longer made | Nothing for a long time | Keep the version you have. Replace it when a new Android version breaks it |
| Android's old settings screens | They're marked as deprecated but still work | Leave them until they don't. Then rebuild `settings/` with Compose |

## What GitHub does by itself

The files are in `.github/workflows/`.

| Name | When | What |
|---|---|---|
| Build | On every push and pull request | Tests, pictures, lint and a release build |
| Website | When `docs/`, `site/` or the changelog change, and after a release | Builds and publishes the website |
| Publish APK | After `tools/drop-release.sh` | Makes the release |
| Release | When the version changes, if the key is in the repository's secrets | Builds, signs and makes the release |

It's a good idea to protect `main`. In the repository's settings under Branches, require the check called
`checks` before merging. Then nothing broken gets in by accident.

## Hand it over

Someone new needs three things: access to the GitHub repository, the signing key with its password, and
[Start here](Start-here.md). Give them the key in person or with a password manager and never by e-mail.
Then let them make a release while you watch.
