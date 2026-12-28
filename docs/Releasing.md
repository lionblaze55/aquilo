# Releasing

## The signing key

Android only installs an update if it's signed with the same key as the app that's already there. So
every release has to be signed with Aquilo's key. If the key is lost, nobody can update and everyone
has to uninstall first. Keep a backup in a safe place and never put it in the code.

To sign with it, set these before you build:

| Variable | What it is |
|---|---|
| `AQUILO_KEYSTORE` | where the key file is |
| `AQUILO_KEYSTORE_PASSWORD` | the password of the file |
| `AQUILO_KEY_ALIAS` | the name of the key in the file |
| `AQUILO_KEY_PASSWORD` | the password of the key |

Without them the build uses the debug key of your computer. That's fine for trying things out but not
for a release. This shows which key an app was signed with
(`apksigner` is in the `build-tools` folder of the Android SDK):

```
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

The SHA-256 digest has to be
`460b0714eb9b854b3db832e6ee94b03af0242334ad514092aff94f4af1626af7`.

## Making a release

1. Check that the [Build](https://github.com/lionblaze55/aquilo/actions/workflows/build.yml) on
   `main` is green.
2. Build it with `./gradlew assembleRelease`. Check the key as above and try it on a phone. Look at a
   widget too, since release builds can break those.
3. In `app/build.gradle.kts` add 1 to `versionCode` and raise `versionName`.
4. Add a section for the version at the top of `CHANGELOG.md`. People see it in the update popup, so
   write it for them.
5. Commit and push to `main`.
6. Run `tools/drop-release.sh`. It builds and signs the app and pushes it to the `apk-drop` branch.
   GitHub then makes the release and updates the website.
7. Open the [latest release](https://github.com/lionblaze55/aquilo/releases/latest) and check that the
   app is attached.

A version that already has a release is skipped, so running it twice does no harm.

## If a release is broken

You can't take back an update that people have installed. Undo the change with `git revert`, raise the
version again and release that. The app offers it to everyone at the next check.

## Releasing without your own computer

GitHub can build and sign releases by itself whenever `versionName` changes. For that it needs the key
in the repository's secrets: `AQUILO_KEYSTORE_BASE64` (the key file as base64 text),
`AQUILO_KEYSTORE_PASSWORD`, `AQUILO_KEY_ALIAS` and `AQUILO_KEY_PASSWORD`. Until those are there,
`.github/workflows/release.yml` does nothing and you need the script above.

## The update popup

The app looks for the latest release on GitHub (`data/AppUpdater.kt`). For that to keep working a
release needs a tag like `v1.5.0` and one `.apk` file. The script does both.

## The website

It's made from `site/` and `docs/` by `site/build.py`. GitHub publishes it by itself when one of them
changes on `main`. To see it on your computer first:

```
pip install markdown
python site/build.py
python -m http.server -d _site
```

A new page in `docs/` also needs a line in the `WIKI` list in `site/build.py` and one in `docs/Home.md`.
