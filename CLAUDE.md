# CLAUDE.md

GymTracker: offline workout log, native Android (Kotlin, Compose, Material 3). One Gradle module, `app`. Package `com.konradmalinowski.gymtracker`. Versions live in `gradle/libs.versions.toml`.

`docs/expo/` belongs to the Expo app that 2.0 replaced. Product background is still useful there; the architecture is not.

`site/` is the [project page](https://konradxmalinowski.github.io/gymtracker/): plain HTML, CSS and one script, no build step, English in the root and Polish in `pl/`. `pages.yml` publishes it from `main`. `console.js` copies the workout screen, so a change to `Progression.kt`, `Tally.kt` or the dark theme belongs there too.

## Commands

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug   # CI job "Verify"
./gradlew connectedDebugAndroidTest                   # CI job "Device tests"; needs a device, installs as a separate .debug app
./gradlew assembleRelease                             # minified; signed via keystore.properties
tools/release.sh --dry-run                            # release from main; without the flag it publishes
```

## Layout (`app/src/main/java/com/konradmalinowski/gymtracker`)

| Package | Contents |
| --- | --- |
| `domain` | Pure Kotlin: units, one-rep max, records, progression, plates, dates. No Android imports. |
| `data/db` | Room entities, DAOs, the `v_working_set` view, catalog seeding from `assets/exercises.catalog.json` (built by `tools/catalog/build.py`, never edited by hand) |
| `data/repo` | Repositories, the only callers of DAOs besides transfer |
| `data/settings` | Typed settings over DataStore |
| `data/transfer` | JSON backup, CSV export, import, migration of the Expo database. `OtherApps` reads Strong and Hevy files, `ExerciseMatcher` finds their exercises in the library |
| `update` | Finds the latest GitHub release, downloads the APK and hands it to `PackageInstaller` |
| `notifications` | Rest timer and reminders (AlarmManager, receivers) |
| `ui` | One package per area; screen and ViewModel side by side. `ui/lock` covers the whole app when the lock is on. Shared pieces in `ui/components`, tokens in `ui/theme`. |

Flow: DAO `Flow` -> repository -> ViewModel `StateFlow` -> composable. ViewModels never touch DAOs.

## Rules that are easy to break

- Weights are stored in kilograms, distances in metres. Convert only for display and input, through `domain/Units.kt`.
- A workout belongs to the day it started (`local_date`), not to a UTC timestamp.
- Statistics and records read `v_working_set`, never `workout_set` directly. The view leaves out unfinished workouts, deleted rows and incomplete sets, and gives warm-up, assisted and partial sets no volume.
- Rows are soft-deleted (`deleted_at`). Every new query has to filter them.
- Table and column names match the Expo schema on purpose: the backup format and the legacy migration depend on it. `DataTest` checks this against `androidTest/assets/expo-schema.sql`.
- The JSON backup must stay readable by older exports. Change `BackupCodec` only together with `TransferTest`.
- Changing an entity means a new database version, a Room migration and the exported schema in `app/schemas`. Never use a destructive migration; users have no server copy.
- `workout_active_state` and the saved sets let a workout survive process death. Write each set when it is logged, not when the workout ends.
- `INTERNET` and `REQUEST_INSTALL_PACKAGES` are there only for the `update` package, which reads the latest GitHub release and sends no user data. Nothing else may go online. Each release needs a `vX.Y.Z` tag, one APK signed with the release key and a higher `versionCode`.
- Health Connect is optional and off by default; it may use only `WRITE_EXERCISE` and `READ_WEIGHT`.
- A plan file (`PlanFile`) carries no ids and no history. Exercises are matched by slug, then by name.

## UI

- `docs/design.md` holds the direction and the role of each screen. In short: a logbook on a squat rack, sets counted with tally marks (`Tally`), one focal point per screen on a `Panel`. Tabular condensed numerals, hairline rules, flat surfaces, small radii. Teal is the accent, green means completed, amber means a record. Do not use those colours for anything else.
- Colours, type and shapes come from `ui/theme/Theme.kt`, never from literals in a screen. The splash screen and the widget are drawn outside Compose and use `res/values/colors.xml`; keep it equal to the theme.
- Touch targets are at least 48dp and text meets WCAG AA in both themes. Check 360dp width at 150% font size.
- Strings are inline and bilingual: `tr("English", "Polski")`. Count nouns with `count(n, Noun.X)`, because Polish has three plural forms. Polish texts avoid gendered forms. Only the widget and shortcuts use `res/values` and `values-pl`. No em or en dashes.

## Conventions

- Conventional Commits, header up to 120 characters.
- User-visible changes go into `CHANGELOG.md`.
- `res/mipmap-anydpi-v26` keeps its suffix: without it resource linking fails, even though lint suggests removing it.
