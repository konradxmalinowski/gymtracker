# GymTracker

Offline workout log for Android. Plans, sets, rest timer, records, body measurements, daily goals and reminders. No account and no server: your data stays on the phone. The app goes online only to look for its own updates.

[![CI](https://github.com/konradxmalinowski/gymtracker/actions/workflows/ci.yml/badge.svg)](https://github.com/konradxmalinowski/gymtracker/actions/workflows/ci.yml)

**[Download the latest APK](https://github.com/konradxmalinowski/gymtracker/releases/latest)** (Android 8.0 or newer), or try the workout screen on the [project page](https://konradxmalinowski.github.io/gymtracker/).

<p>
  <img src="docs/screenshots/today.png" width="24%" alt="Today: the next workout with its exercises, and this week">
  <img src="docs/screenshots/workout.png" width="24%" alt="Workout in progress: logged sets, the rest timer and the controls for the next set">
  <img src="docs/screenshots/progress.png" width="24%" alt="Progress: what improved over three months and by how much">
  <img src="docs/screenshots/exercises.png" width="24%" alt="Exercise library with search, filters and recently trained exercises">
</p>

## What it does

- Workouts from a plan or from scratch, with last time's values, a suggested next step, supersets, warm-up and drop sets, plate calculator, stopwatch and a rest timer that keeps running in the background
- Library of 2791 exercises with search and filters, 873 of them with pictures, plus your own exercises
- Training plans split into days with their own weekdays, ready-made plans, deload weeks, and plans shared as a file
- What improved and what stands still, records, estimated one-rep max, volume charts, weekly sets per muscle, goals and a workout calendar
- Body weight, measurements and progress photos with side-by-side comparison
- Daily goals and reminders you can answer from the notification
- Weekly automatic backup, ZIP or JSON backup and import, CSV export
- Import of workouts from Strong and Hevy
- Optional lock with a fingerprint, face or the phone's screen lock
- Home screen widget, optional Health Connect sync
- Updates from inside the app, with a daily check you can switch off
- English and Polish, light and dark theme, kilograms or pounds

## Updating from the Expo version (1.x)

1. In the old app, export a JSON backup and save any progress photos you want to keep.
2. Uninstall the old app. Android refuses to install 2.0 over it, because the two are signed with different keys.
3. Install 2.0 and open **Profile > Backup and import**.

Uninstalling deletes the old app's data, so check that the backup file is somewhere safe first.

## Build

You need JDK 17 or newer and the Android SDK (platform 37).

```bash
./gradlew installDebug                 # build and install, next to an official release
./gradlew testDebugUnitTest            # unit tests
./gradlew connectedDebugAndroidTest    # data and screen tests, needs a device
./gradlew lintDebug
./gradlew assembleRelease
```

A release build is signed with the key described in `keystore.properties` in the project root (git-ignored):

```properties
storeFile=/path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Without that file the release build uses the debug key. It runs, but it cannot update an installed official release.

## Stack

Kotlin, Jetpack Compose with Material 3, Room, DataStore, Navigation Compose, Hilt, Coroutines. [CLAUDE.md](CLAUDE.md) describes how the code is laid out and [docs/design.md](docs/design.md) how the screens are designed. [docs/expo](docs/expo) is the history of the earlier Expo app and does not describe this code.

## Exercise data

The library merges six open databases. Sources, authors and licences are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), and [tools/catalog](tools/catalog/README.md) explains how to rebuild it. `exercises.catalog.json` and `exercises.notes.pl.json` are shared under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).

## Contributing

Bug reports, ideas, translations and pull requests are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md). Please report security problems privately, as described in [SECURITY.md](SECURITY.md).

## Licence

The code is under the [MIT License](LICENSE). The exercise library has its own licence, described above.
