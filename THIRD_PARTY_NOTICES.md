# Third-party notices

## Exercise library

`app/src/main/assets/exercises.catalog.json` and `exercises.notes.pl.json` are an adaptation of the databases below. Entries were merged, duplicates removed, names corrected, fields mapped to the app's own categories and Polish names added. The merged files are shared under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).

| Source | Used for | Licence |
|---|---|---|
| [yuhonas/free-exercise-db](https://github.com/yuhonas/free-exercise-db) | 873 exercises and all pictures | [Unlicense](https://unlicense.org) (public domain) |
| [movekit-dev/exercise-database](https://github.com/movekit-dev/exercise-database) | exercises, Polish names and descriptions | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| [rfivesix/OpenExerciseDB](https://github.com/rfivesix/OpenExerciseDB) | exercises and instructions | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) |
| [plataformafitness/exercises-library](https://github.com/plataformafitness/exercises-library) | exercises and instructions | MIT, Copyright (c) 2026 Hasan Emir Yıldırım |
| [kinetic-place/exercises-db](https://github.com/kinetic-place/exercises-db) | exercises and instructions | MIT, Copyright (c) 2026 Kinetic.place |
| [Glowupp-app/open-exercisedb](https://github.com/Glowupp-app/open-exercisedb) | exercises and instructions | MIT, Copyright (c) 2026 Glowupp-app |

- Exercise data by MoveKit (https://movekit.com), licensed under CC BY 4.0.
- Exercise data from openexercisedb, licensed under CC BY-SA 4.0, derived in part from the [wger project](https://wger.de). The individual wger contributors are listed in its [ATTRIBUTION.md](https://github.com/rfivesix/OpenExerciseDB/blob/main/ATTRIBUTION.md).
- Pictures, animations and videos of these sources are not included, except the public-domain pictures from free-exercise-db.

### MIT License

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

## Code libraries in the app

Under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0):

- AndroidX: Activity, Compose, Core, DataStore, ExifInterface, Health Connect, Hilt Navigation, Lifecycle, Navigation, Room, SplashScreen
- Material Icons
- Dagger and Hilt
- Kotlin, kotlinx.coroutines and kotlinx.serialization
- Coil, Okio, Accompanist and Guava
- [Reorderable](https://github.com/Calvin-LL/Reorderable) by Calvin Liang

The Checker Framework annotations, brought in by Guava, are under the MIT License.

Exact versions are in [gradle/libs.versions.toml](gradle/libs.versions.toml).
