# Make it your own

You can make your own app from Aquilo. The licence is the GPL-3.0, so yours has to be open source under
the GPL-3.0 too. Say that it's based on Aquilo, keep the notices in `THIRD_PARTY_NOTICES.md` and give it a
name and icon of its own.

## Give it a new identity

Do these first. Otherwise your app and Aquilo get in each other's way.

1. **Its id.** In `app/build.gradle.kts` change `applicationId` to something of yours, like
   `com.example.myweather`. Phones tell apps apart by it. Leave `namespace` alone, since that's only
   where the code is.
2. **Its name.** Change `app_name` in `app/src/main/res/values/strings.xml` and in
   `app/src/debug/res/values/strings.xml`. Then search the code for `Aquilo` in quotes. It's in the
   welcome screen, the menu, About, the update popup and the text that's shared.
3. **Its updates.** In `data/AppUpdater.kt` change the address to your repository. If you skip this your
   app offers people Aquilo's updates, and they won't install.
4. **Who's asking.** In `data/services/Http.kt` change `USER_AGENT` to your app's name and a way to reach
   you. Weather services use it to contact you before they block something.
5. **Its key.** Make your own in Android Studio with Build, then Generate Signed App Bundle or APK.
   [Releasing](Releasing.md) says how to use it.
6. **Its icon.** In Android Studio right-click `res`, then New, then Image Asset. It replaces the
   `ic_launcher` files.

## Then the rest

- `README.md`, `CHANGELOG.md` and `site/` for your own story. The address of the website is in
  `site/template.html` and `site/build.py`.
- `tools/drop-release.sh`, `tools/publish-apk.yml` and `.github/workflows/release.yml` put the name in the
  file they publish.
- `settings.gradle.kts` has the name Android Studio shows.
- The colours of the sky and the cards: [Change how something looks](Recipes.md#change-how-something-looks).

## If you want to earn money with it

Open-Meteo's free service is only for apps that don't. You'd need their paid plan and a key. The other
services have rules of their own. They're listed in [Data sources](Data-sources.md).

## Keep up with Aquilo

To get later changes from Aquilo into yours:

```
git remote add aquilo https://github.com/lionblaze55/aquilo.git
git fetch aquilo
git merge aquilo/main
```

That's easiest when you change few of the existing files and put your own things in new ones.
