# Army Knife

A modern rebuild of the classic Android utility app: practical tools and reference tables in one app,
in English and German.

- Tools: flashlight, timer, stopwatch, calculator (exact arithmetic), unit converter, compass, level, ruler,
  magnifier, mirror, counter, world clock, sun and eclipse times, sound meter, date maths with holidays,
  decision helpers (lists, finger chooser), kitchen helpers, and money (unit prices, currency, tips).
- Lookup tables for travel, science and everyday use.
- Home screen with search, home-screen widgets (timer, world clock, sun, …) and app shortcuts.

The design rules every screen follows are in [DESIGN.md](DESIGN.md).

## Setup

- Android SDK (compileSdk 37) and JDK 17; open the folder in Android Studio or use the Gradle wrapper.
- Modules: `:app` and `:exactreal` (AOSP's exact real arithmetic from the retired ExactCalculator, used by
  the calculator; local changes are marked `ArmyKnife:`).
- `data/` holds the source data (lookup tables, icons, sounds, sun data) the app's assets are built from.

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug         # install on a connected device/emulator
./gradlew testDebugUnitTest
scripts/check.sh               # lint + unit tests: run before every merge
```

Before a change is merged, `scripts/check.sh` must pass: `lintDebug` with 0 errors and all unit tests. There is
no CI, so it runs by hand on the PR branch. Lint matters beyond style: unit tests run on the JVM, so only lint's
NewApi check catches calls that Android 8–12 lack.

Kotlin + Jetpack Compose; minSdk 26.

## Install

Each release's APK is attached to its [GitHub release](https://github.com/akzepabel/armyknife-fdroid/releases), signed
by the developer. [Obtainium](https://github.com/ImranR98/Obtainium) can follow this repository and keep the app up to
date: add `https://github.com/akzepabel/armyknife-fdroid` as an app source.

## Release

Each release is a tag `v<name>` whose commit carries its version in `version.properties` (`code`, `name`):
versionName `major.minor-yyyyMMdd.n`, versionCode `yyyyMMddnn`. So every build of a tag has the same version, as
F-Droid's build server and reproducible builds need; a release build without that stamp stops. Debug builds get
today's date with n = 99 (name `…-dev`), so each one installs over earlier debug builds.

Each minor version gets an entry in [CHANGELOG.md](CHANGELOG.md), and each release a short note (what F-Droid and the
GitHub release show as "What's new") in `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`.
`fastlane/metadata/android/` also holds the store listing: title, short and full description, screenshots and icon.

## Licence

Army Knife's code is free software under the [GNU General Public License v3.0 or later](LICENSE)
(GPL-3.0-or-later). Libraries, fonts, pictures, sounds and data keep their own licences: the data
sources in `data/` and the assets built from them in `app/src/main/assets/` are listed with their
licences in [data/SOURCES.md](data/SOURCES.md), and the app credits each one in Settings → Licences
or on the screen that shows it.
