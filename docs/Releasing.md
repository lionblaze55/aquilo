# Releasing

Releases are built on GitHub, not on someone's laptop, so every APK can be traced to a commit.

## Making a release

1. Add a section for the new version at the top of `CHANGELOG.md` (`## 1.2.16`, then the notes).
2. Bump `versionCode` and `versionName` in `app/build.gradle.kts`, and push to `main`.
3. Publish it, in one of two ways:

**From a signed build (how it's done now).** Run `tools/drop-release.sh`. It builds the signed
release APK, then force-pushes it to the `apk-drop` branch together with its version and the
`main` commit it was built from. The **Publish APK** workflow on that branch
(`tools/publish-apk.yml`, copied onto the branch by the script) creates the tag `v<version>` and a
GitHub release with that version's changelog section as notes, the APK and its SHA-256 checksum.
It then rebuilds the website so the download buttons point at the new APK. The branch only ever
holds the latest drop, so it doesn't grow.

**Fully on GitHub.** If the signing key is stored in the repository secrets (below), the
**Release** workflow (`.github/workflows/release.yml`) does all of it by itself whenever
`versionName` changes on `main`: it builds, signs and publishes. Without the secrets it skips
quietly and leaves releasing to the drop.

Either way a version that already has a release is never published twice.

## Signing

All releases must be signed with the same key, or Android refuses to install them as updates.
Keep a backup of the keystore somewhere safe (as a base64 text file, for example): if it's lost,
the next version can't update existing installs.

For the fully-on-GitHub route, the workflow reads the key from these repository secrets:

| Secret | What it is |
|---|---|
| `AQUILO_KEYSTORE_BASE64` | The keystore file, base64-encoded |
| `AQUILO_KEYSTORE_PASSWORD` | Keystore password |
| `AQUILO_KEY_ALIAS` | Key alias |
| `AQUILO_KEY_PASSWORD` | Key password |

Locally, `./gradlew assembleRelease` uses the same variables if they're set (`AQUILO_KEYSTORE` is
then a path to the file), and the debug key otherwise.

## The website

The site is built by `site/build.py` and published by the **Website** workflow whenever `site/`,
`docs/`, `CHANGELOG.md` or `README.md` change on `main`, and after each release.

- Landing page: `site/pages/index.html`. Shared header and footer: `site/template.html`.
- Styles: `site/assets/style.css`. Screenshots: `site/assets/shots/`.
- The landing page's sky follows the visitor's local time (day, dusk or night with stars) and at
  night leads with the darker screenshots; both are set by a small script in `site/template.html`
  and `site/assets/site.js`. Phones get smaller, fainter clouds (`@media (max-width: 700px)`).
- Wiki pages are the files in `docs/`; add new ones to the `WIKI` list in `site/build.py`.

To preview locally:

```
pip install markdown
python site/build.py
python -m http.server -d _site
```

To refresh the screenshots, run `./gradlew testDebugUnitTest` and copy the ones you want from
`app/build/screens/` into `site/assets/shots/` (as WebP, about 540 px wide).
