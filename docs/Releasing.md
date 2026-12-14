# Releasing

Releases are built on GitHub, not on someone's laptop, so every APK can be traced to a commit.

## Making a release

1. Add a section for the new version at the top of `CHANGELOG.md` (`## 1.2.8`, then the notes).
2. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
3. Push to `main`.

The **Release** workflow (`.github/workflows/release.yml`) notices the new `versionName`. If there's
no tag `v<versionName>` yet, it:

- builds the signed release APK,
- creates the tag and a GitHub release named after the version, with that version's changelog
  section as the notes and the APK and its SHA-256 checksum attached,
- rebuilds the website so the download buttons point at the new APK.

Pushing without changing the version does nothing. You can also start it by hand from the Actions
tab (**Release → Run workflow**); it still won't publish a version that already has a tag.

## Signing

The workflow signs with the keystore stored in the repository secrets:

| Secret | What it is |
|---|---|
| `AQUILO_KEYSTORE_BASE64` | The keystore file, base64-encoded |
| `AQUILO_KEYSTORE_PASSWORD` | Keystore password |
| `AQUILO_KEY_ALIAS` | Key alias |
| `AQUILO_KEY_PASSWORD` | Key password |

All releases must be signed with the same key, or Android refuses to install them as updates. If the
secrets are missing the workflow stops rather than publish an APK signed with a throwaway key.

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
