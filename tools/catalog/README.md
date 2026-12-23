# Exercise catalogue

`build.py` merges six open databases into `app/src/main/assets/exercises.catalog.json` and `exercises.notes.pl.json`. Never edit those two files by hand.

- `names.tsv` holds the Polish names and the duplicates found by hand. Columns: source, original name, Polish name, corrected English name (optional). `=name` marks a duplicate of another row, `-` leaves the row out.
- The base is catalogue version 2, the 873 rows with pictures: `git show v2.1.1:app/src/main/assets/exercises.catalog.json > base.json`
- The sources folder needs:
  - `exercise-database-movekit-dev/data/exercises.json` and `data/i18n/pl.json`
  - `exercises-library-plataformafitness/data/exercises.json`
  - `exercises-db-kinetic-place/en/exercises.json`
  - `open-exercisedb-Glowupp-app/exercises.json`
  - `oedb.json`: the OpenExerciseDB entries as one list with `primary_equipment`, `muscles`, `tracking_type`, `modality`, `mechanic`, `difficulty` and the English translation under `en`

```bash
python3 tools/catalog/build.py base.json path/to/sources
```

After a change raise the version in `build.py` and `CatalogSeeder.BUNDLED_VERSION`, otherwise installed apps keep the old library. Slugs identify exercises in users' histories and backups, so a released slug must stay the same.
