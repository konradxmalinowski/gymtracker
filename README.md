# GymTracker

Offline workout log for Android. Plans, sets, rest timer, records, body measurements, daily goals and reminders. No account, no server, no internet permission: everything stays on the phone.

**[Download the latest APK](https://github.com/konradxmalinowski/gymtracker/releases/latest)** (Android 8.0 or newer)

## What it does

- Workouts from a plan or from scratch, with last time's values, a suggested next step, supersets, warm-up and drop sets, plate calculator, stopwatch and a rest timer that keeps running in the background
- Exercise library with pictures, search and filters, plus your own exercises
- Training plans split into days with their own weekdays, ready-made plans, deload weeks, and plans shared as a file
- Records, estimated one-rep max, volume charts, weekly sets per muscle, goals and a workout calendar
- Body weight, measurements and progress photos with side-by-side comparison
- Daily goals and reminders you can answer from the notification
- Weekly automatic backup, ZIP or JSON backup and import, CSV export
- Home screen widget, optional Health Connect sync
- English and Polish, light and dark theme, kilograms or pounds

## Updating from the Expo version (1.x)

1. In the old app, export a JSON backup and save any progress photos you want to keep.
2. Uninstall the old app. Android refuses to install 2.0 over it, because the two are signed with different keys.
3. Install 2.0 and open **Settings > Backup and import**.

Uninstalling deletes the old app's data, so check that the backup file is somewhere safe first.

## Build

You need JDK 17 or newer and the Android SDK (platform 37).

```bash
./gradlew installDebug                 # build and install on a connected device
./gradlew testDebugUnitTest            # unit tests
./gradlew connectedDebugAndroidTest    # database and backup tests, needs a device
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

Kotlin, Jetpack Compose with Material 3, Room, DataStore, Navigation Compose, Hilt, Coroutines. [CLAUDE.md](CLAUDE.md) describes how the code is laid out. `docs/`, `plans/` and `reports/` are the history of the earlier Expo app and do not describe this code.
