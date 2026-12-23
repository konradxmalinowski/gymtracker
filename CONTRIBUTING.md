# Contributing

Bug reports, ideas, better translations and code are all welcome. For anything larger than a small fix, open an issue first, so that nobody writes code that does not fit the app.

By contributing you agree that your code is released under the [MIT License](LICENSE), and changes to the exercise library under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md).

## What fits

- The app works without an account, a server, ads or analytics. That will not change.
- It goes online only to look for its own updates.
- Logging a set has to stay quick, so new features should not add steps to it.

## Set up

You need JDK 17 or newer and the Android SDK (platform 37). Android Studio installs both.

```bash
git clone https://github.com/konradxmalinowski/gymtracker.git
cd gymtracker
./gradlew installDebug
```

No keys or secrets are needed. A debug build cannot be installed over an official release, because the signing keys differ. Do not uninstall an official release that holds your real workouts without a backup.

## Before a pull request

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug   # the same as CI
./gradlew connectedDebugAndroidTest                   # for database or backup changes
```

`connectedDebugAndroidTest` removes the app and its data from the connected device when it finishes. Use an emulator.

- Read [CLAUDE.md](CLAUDE.md) first. It is short, and it lists the code layout and the rules that are easy to break: units, soft deletion, migrations and the backup format.
- Write texts in both languages with `tr("English", "Polski")`. If you do not speak Polish, say so in the pull request and leave the English text in both places.
- For a change on screen, check light and dark theme, and a 360dp wide screen at 150% font size. Add screenshots to the pull request.
- Use [Conventional Commits](https://www.conventionalcommits.org), for example `fix: keep the rest timer after a restart`.
- Add changes that users will notice to `CHANGELOG.md`.

## Exercise library

Do not edit `exercises.catalog.json` by hand. Names and translations live in `tools/catalog/names.tsv`, and [tools/catalog/README.md](tools/catalog/README.md) explains how to rebuild the library. Add only data and pictures whose licence allows it, and list the source in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Publishing your own version

Change `applicationId` in `app/build.gradle.kts`, and the repository address in `update/Updater.kt` and `ui/settings/SettingsScreen.kt`. Otherwise your build will offer updates from this repository, and Android will refuse them because of the different key.

## Releases (maintainer)

1. Raise `versionCode` and `versionName`, and date the entry in `CHANGELOG.md`.
2. Run the checks above, then `./gradlew assembleRelease` with the release key in `keystore.properties`.
3. Merge, then publish a GitHub release with the tag `vX.Y.Z` and exactly one APK. Installed apps find it on their own.
