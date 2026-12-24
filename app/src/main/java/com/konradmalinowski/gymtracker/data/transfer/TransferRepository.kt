package com.konradmalinowski.gymtracker.data.transfer

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.konradmalinowski.gymtracker.BuildConfig
import com.konradmalinowski.gymtracker.data.db.ExerciseEntity
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.data.db.SessionExerciseEntity
import com.konradmalinowski.gymtracker.data.db.SetEntity
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.repo.orderSets
import com.konradmalinowski.gymtracker.data.repo.setLabels
import com.konradmalinowski.gymtracker.data.repo.type
import com.konradmalinowski.gymtracker.data.settings.DeviceKeys
import com.konradmalinowski.gymtracker.data.settings.SettingKeys
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.domain.SetType
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.clockTime
import com.konradmalinowski.gymtracker.domain.estimateOneRm
import com.konradmalinowski.gymtracker.domain.fold
import com.konradmalinowski.gymtracker.domain.newId
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.domain.volumeOf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ImportCount(val label: String, val create: Int, val update: Int, val unchanged: Int)

/** A file the person picked: either a backup or a table of workouts. */
sealed interface ImportFile {
    data class Backup(val bundle: Bundle) : ImportFile
    data class Csv(val text: String, val file: CsvFile) : ImportFile
}

data class ImportPreview(val counts: List<ImportCount>, val warnings: List<String>, val exportedAt: Long?)

@Singleton
class TransferRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: GymDatabase,
    private val settings: SettingsRepository,
    private val records: RecordRepository,
    private val photos: PhotoStore,
) {
    // region Export

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val sql = db.openHelper.readableDatabase
        val tables = TABLES.associate { spec ->
            val where = when (spec.name) {
                "exercise" -> "WHERE source = 'custom'"
                "exercise_muscle" -> "WHERE exercise_id IN (SELECT id FROM exercise WHERE source = 'custom')"
                "workout_set" -> "ORDER BY set_index, created_at"
                else -> ""
            }
            spec.name to sql.query("SELECT * FROM `${spec.name}` $where").rows()
        }
        val refs = db.exercises().catalog().associate { it.id to ExerciseRef(it.catalogSlug, it.nameEn) }
        encodeBackup(Bundle(tables, settings.exportRaw(), refs), BuildConfig.VERSION_NAME, System.currentTimeMillis())
    }

    suspend fun exportCsv(): String = withContext(Dispatchers.IO) {
        val dao = db.workouts()
        val formula = settings.current().oneRmFormula
        val exercises = (db.exercises().catalog() + db.exercises().all()).associateBy { it.id }
        val recordSets = db.openHelper.readableDatabase
            .query("SELECT DISTINCT workout_set_id AS id FROM personal_record WHERE workout_set_id IS NOT NULL").rows().mapTo(mutableSetOf()) { it["id"] }
        val lines = dao.completedSessions().flatMap { session ->
            val sets = dao.sessionSets(session.id).groupBy { it.sessionExerciseId }
            dao.exercises(session.id).flatMap { entry ->
                val ordered = orderSets(sets[entry.id].orEmpty().filter { it.isCompleted })
                val labels = setLabels(ordered)
                ordered.map { set ->
                    val exercise = exercises[entry.exerciseId]
                    listOf(
                        session.localDate, set.performedAt.clockTime(), session.id, session.title,
                        session.planNameSnapshot.orEmpty(), session.planDayNameSnapshot.orEmpty(),
                        exercise?.nameEn ?: entry.exerciseNameSnapshot, exercise?.catalogSlug.orEmpty(), entry.exerciseId,
                        labels.getValue(set.id), set.setType, (set.type == SetType.WARMUP).toString(),
                        set.weightKg.plain(), set.weightKg?.let { WeightUnit.LB.fromKg(it) }.plain(), set.reps?.toString().orEmpty(),
                        set.rpe.plain(), set.durationSeconds?.toString().orEmpty(), set.distanceM.plain(),
                        volumeOf(set.type, set.weightKg, set.reps).plain(),
                        estimateOneRm(set.type, set.weightKg, set.reps, formula).plain(),
                        (set.id in recordSets).toString(), set.note.orEmpty(), session.notes.orEmpty(),
                    )
                }
            }
        }
        encodeCsv(listOf(CSV_HEADER) + lines)
    }

    private fun Double?.plain() = this?.let { trimNumber(it, 3).replace(',', '.') }.orEmpty()

    suspend fun read(uri: Uri): String = withContext(Dispatchers.IO) {
        input(uri).use { decodeText(it.readBytes()) }
    }

    /** The app that holds the file, such as a cloud drive without a connection, can fail in its own ways. */
    private fun input(uri: Uri): InputStream = try {
        context.contentResolver.openInputStream(uri)
    } catch (e: Exception) {
        Log.w("GymTracker", "File not opened", e)
        null
    } ?: throw InvalidBackupException(tr("The file could not be opened. If it is in the cloud, download it to the phone first.", "Nie udało się otworzyć pliku. Jeśli jest w chmurze, najpierw pobierz go na telefon."))

    suspend fun write(uri: Uri, text: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.encodeToByteArray()) }
            ?: throw InvalidBackupException(tr("The file could not be written.", "Nie udało się zapisać pliku."))
    }

    suspend fun writeZip(uri: Uri) = withContext(Dispatchers.IO) {
        val json = exportJson()
        val names = db.openHelper.readableDatabase.query("SELECT file_name, thumb_name FROM progress_photo WHERE deleted_at IS NULL").rows()
            .flatMap { it.values }.filterIsInstance<String>().distinct()
        val avatar = db.profile().get()?.avatarFileName
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw InvalidBackupException(tr("The file could not be written.", "Nie udało się zapisać pliku."))
        out.use { writeArchive(it, json, names.map(photos::photo).filter(File::exists), listOfNotNull(avatar?.let(photos::avatar)?.takeIf(File::exists))) }
    }

    // endregion
    // region Import

    /** Images from an opened archive wait here until the import is confirmed. */
    private val staging = File(context.cacheDir, "import")

    suspend fun open(uri: Uri): ImportFile = withContext(Dispatchers.IO) {
        staging.deleteRecursively()
        input(uri).buffered().use {
            it.mark(4)
            // A single read may return less when the file comes over a network.
            val head = ByteArray(4) { _ -> it.read().toByte() }
            it.reset()
            val text = if (isZip(head)) {
                readArchive(it, staging) ?: throw InvalidBackupException(tr("This file is not a GymTracker backup.", "To nie jest kopia zapasowa GymTrackera."))
            } else {
                decodeText(it.readBytes())
            }
            if (text.trimStart('\uFEFF', ' ', '\n', '\r', '\t').startsWith("{")) ImportFile.Backup(decodeBackup(text)) else ImportFile.Csv(text, readCsv(text))
        }
    }

    fun forgetOpened() {
        staging.deleteRecursively()
    }

    private fun hasPhoto(name: String?) = photos.exists(name) || (!name.isNullOrEmpty() && '/' !in name && File(staging, "photos/$name").exists())

    private fun moveStagedImages() {
        fun move(folder: String, target: (String) -> File) = File(staging, folder).listFiles().orEmpty().forEach { file ->
            if (!target(file.name).exists()) file.copyTo(target(file.name))
        }
        move("photos", photos::photo)
        move("avatars", photos::avatar)
        staging.deleteRecursively()
    }

    suspend fun preview(bundle: Bundle, replace: Boolean): ImportPreview = withContext(Dispatchers.IO) {
        val sql = db.openHelper.readableDatabase
        val (tables, warnings) = resolve(bundle)
        val hidden = hiddenIds(tables)
        val counts = TABLES.filter { it.label != null }.mapNotNull { spec ->
            val rows = tables[spec.name].orEmpty().ifEmpty { return@mapNotNull null }
            val shown = rows.filter { it["id"] == null || it["id"] !in hidden }
            if (replace) return@mapNotNull if (shown.isEmpty()) null else ImportCount(spec.label!!, shown.size, 0, 0)
            val stamps = existingStamps(sql, spec)
            val states = rows.groupingBy { row ->
                val local = stamps[spec.keys.map { row[it] }]
                if (local == null) (if (row in shown) "create" else "hidden") else if (row.stamp(spec) > local) "update" else "same"
            }.eachCount()
            ImportCount(spec.label!!, states["create"] ?: 0, states["update"] ?: 0, states["same"] ?: 0).takeIf { it.create + it.update + it.unchanged > 0 }
        }
        ImportPreview(counts, warnings, bundle.exportedAt)
    }

    /** Merge keeps whichever version of a row is newer. Replace saves a backup first, then clears everything. */
    suspend fun import(bundle: Bundle, replace: Boolean): List<String> = withContext(Dispatchers.IO) {
        if (replace) saveSafetyBackup()
        val replaced = if (replace) db.workouts().completedIds() else emptyList()
        val warnings = db.withTransaction {
            val sql = db.openHelper.writableDatabase
            val (tables, notes) = resolve(bundle)
            if (replace) clearUserData(sql)
            // One row without its parent must not turn away the whole file. What is still broken at the end is cleaned up below.
            sql.execSQL("PRAGMA defer_foreign_keys = ON")
            val activePlan = firstId(sql, "SELECT id FROM plan WHERE is_active = 1 AND deleted_at IS NULL")
            val running = firstId(sql, "SELECT id FROM workout_session WHERE status = 'in_progress'")
            for (spec in TABLES) write(sql, spec, tables[spec.name].orEmpty())
            enforceSingles(sql, activePlan, running)
            val orphans = removeOrphans(sql)
            if (orphans == 0) notes else notes + tr("Entries left out because the file does not have what they belong to: $orphans.", "Wpisy pominięte, bo w pliku brakuje tego, do czego należą: $orphans.")
        }
        moveStagedImages()
        val importable = bundle.settings.filterKeys { it in SettingKeys.all }
        if (importable.isNotEmpty()) settings.setAll(importable)
        // Workouts from the file can be older than the last copy sent to Health Connect.
        settings.queueHealthDeletes(replaced)
        settings.setRaw(DeviceKeys.HEALTH_LAST_WRITE, "0")
        recompute()
        warnings
    }

    /** Drops a reference that may be empty, otherwise the row itself, until every reference leads somewhere. Returns the number of rows dropped. */
    private fun removeOrphans(sql: SupportSQLiteDatabase): Int {
        var removed = 0
        while (true) {
            val broken = sql.query("PRAGMA foreign_key_check").rows().ifEmpty { return removed }
            for (row in broken) {
                val table = row["table"] as String
                val link = sql.query("PRAGMA foreign_key_list(`$table`)").rows().first { it["id"] == row["fkid"] }
                if (link["on_delete"] == "SET NULL") sql.execSQL("UPDATE `$table` SET `${link["from"]}` = NULL WHERE rowid = ?", arrayOf(row["rowid"]))
                else {
                    sql.execSQL("DELETE FROM `$table` WHERE rowid = ?", arrayOf(row["rowid"]))
                    removed++
                }
            }
        }
    }

    private fun firstId(sql: SupportSQLiteDatabase, query: String) = sql.query(query).use { if (it.moveToFirst()) it.getString(0) else null }

    private fun Row.stamp(spec: TableSpec) = (this[spec.stamp] as? Number)?.toLong() ?: 0L

    private fun existingStamps(sql: SupportSQLiteDatabase, spec: TableSpec): Map<List<Any?>, Long> {
        val hasStamp = spec.stamp in sql.columnsOf(spec.name)
        val columns = spec.keys + if (hasStamp) listOf(spec.stamp) else emptyList()
        return sql.query("SELECT ${columns.joinToString()} FROM `${spec.name}`").rows()
            .associate { row -> spec.keys.map { row[it] } to if (hasStamp) row.stamp(spec) else Long.MAX_VALUE }
    }

    private fun write(sql: SupportSQLiteDatabase, spec: TableSpec, rows: List<Row>) {
        if (rows.isEmpty()) return
        val columns = sql.columnsOf(spec.name)
        val stamps = existingStamps(sql, spec)
        for (row in rows) {
            val known = row.filterKeys { it in columns }
            val local = stamps[spec.keys.map { row[it] }]
            if (local == null) {
                val names = known.keys.toList()
                sql.execSQL(
                    "INSERT OR IGNORE INTO `${spec.name}` (${names.joinToString { "`$it`" }}) VALUES (${names.joinToString { "?" }})",
                    names.map { known[it] }.toTypedArray(),
                )
            } else if (row.stamp(spec) > local) {
                val names = known.keys.filter { it !in spec.keys && it != "id" }
                sql.execSQL(
                    "UPDATE OR IGNORE `${spec.name}` SET ${names.joinToString { "`$it` = ?" }} WHERE ${spec.keys.joinToString(" AND ") { "`$it` = ?" }}",
                    (names.map { known[it] } + spec.keys.map { known[it] }).toTypedArray(),
                )
            }
        }
    }

    private suspend fun saveSafetyBackup() {
        val folder = File(context.filesDir, "exports").apply { mkdirs() }
        File(folder, "before-replace-${LocalDate.now()}-${System.currentTimeMillis()}.json").writeText(exportJson())
        folder.listFiles().orEmpty().filter { it.name.startsWith("before-replace") }.sortedByDescending { it.lastModified() }.drop(3).forEach { it.delete() }
    }

    private fun clearUserData(sql: SupportSQLiteDatabase) {
        sql.execSQL("DELETE FROM personal_record")
        sql.execSQL("DELETE FROM active_session_state")
        TABLES.reversed().filter { it.name != "exercise" && it.name != "exercise_muscle" }.forEach { sql.execSQL("DELETE FROM `${it.name}`") }
        sql.execSQL("DELETE FROM exercise WHERE source = 'custom'")
    }

    /** One active plan and one running workout at most: what was on this phone wins, otherwise the newest row. */
    private fun enforceSingles(sql: SupportSQLiteDatabase, localPlan: String?, localSession: String?) {
        (localPlan ?: firstId(sql, "SELECT id FROM plan WHERE is_active = 1 AND deleted_at IS NULL ORDER BY updated_at DESC"))
            ?.let { sql.execSQL("UPDATE plan SET is_active = 0 WHERE is_active = 1 AND id <> ?", arrayOf(it)) }
        (localSession ?: firstId(sql, "SELECT id FROM workout_session WHERE status = 'in_progress' ORDER BY started_at DESC"))
            ?.let { sql.execSQL("UPDATE workout_session SET status = 'discarded' WHERE status = 'in_progress' AND id <> ?", arrayOf(it)) }
    }

    /** Points every exercise reference at an exercise that exists here and leaves out rows that cannot be placed. */
    private suspend fun resolve(bundle: Bundle): Pair<Map<String, List<Row>>, List<String>> {
        val local = (db.exercises().catalog() + db.exercises().all()).distinctBy { it.id }
        val ids = local.mapTo(mutableSetOf()) { it.id }
        val bySlug = local.filter { it.catalogSlug != null }.associateBy { it.catalogSlug }
        val byName = local.associateBy { it.nameEn.fold() }
        val incoming = bundle.tables["exercise"].orEmpty().mapTo(mutableSetOf()) { it["id"] as String }

        fun target(id: String?): String? = when {
            id == null -> null
            id in ids || id in incoming -> id
            else -> bundle.exerciseRefs[id]?.let { ref ->
                bySlug[ref.slug] ?: ref.name?.let { byName[it.fold()] ?: byName[it.substringBeforeLast(" (").fold()] }
            }?.id
        }

        val recreated = mutableMapOf<String, Row>()
        var dropped = 0
        var missingPhotos = 0
        val now = System.currentTimeMillis()
        val tables = bundle.tables.mapValues { (table, rows) ->
            when (table) {
                "exercise_user_data", "exercise_video", "plan_day_exercise", "session_exercise", "workout_set" -> rows.mapNotNull { row ->
                    val id = row["exercise_id"] as? String
                    val found = target(id) ?: id?.takeIf { table == "session_exercise" || table == "workout_set" }?.also {
                        // Training history is never dropped: an unknown exercise comes back as a custom one.
                        val name = bundle.exerciseRefs[it]?.name ?: tr("Imported exercise", "Zaimportowane ćwiczenie")
                        recreated[it] = mapOf(
                            "id" to it, "source" to "custom", "name_en" to name, "name_search" to name.fold(), "aliases" to "[]",
                            "tracking_type" to "weight_reps", "instructions" to "[]", "images" to "[]", "created_at" to now, "updated_at" to now,
                        )
                    }
                    if (found == null) dropped++
                    found?.let { row + ("exercise_id" to it) }
                }
                "target" -> rows.mapNotNull { row ->
                    val id = row["exercise_id"] as? String ?: return@mapNotNull row
                    target(id)?.let { row + ("exercise_id" to it) }
                }
                "progress_photo" -> rows.filter { row ->
                    hasPhoto(row["file_name"] as? String).also { if (!it) missingPhotos++ }
                }
                else -> rows
            }
        }.toMutableMap()
        // Two source ids can land on the same local exercise; its personal data is keyed by exercise, so keep the newest.
        tables["exercise_user_data"] = tables["exercise_user_data"].orEmpty().sortedByDescending { (it["updated_at"] as? Number)?.toLong() ?: 0 }.distinctBy { it["exercise_id"] }
        tables["exercise"] = tables["exercise"].orEmpty() + recreated.values

        val warnings = buildList {
            if (recreated.isNotEmpty()) add(if (recreated.size == 1) tr("1 exercise is not in the library and will be added as a custom exercise.", "1 ćwiczenia nie ma w bibliotece, zostanie dodane jako własne.") else tr("${recreated.size} exercises are not in the library and will be added as custom exercises.", "Ćwiczenia spoza biblioteki, które zostaną dodane jako własne: ${recreated.size}."))
            if (dropped > 0) add(tr("$dropped plan or note entries point to exercises that no longer exist and will be skipped.", "Wpisy planów lub notatek do ćwiczeń, które już nie istnieją, zostaną pominięte: $dropped."))
            if (missingPhotos > 0) add(tr("$missingPhotos progress photos are listed but this backup has no image files. A full backup (ZIP) includes them.", "Zdjęcia, których plików nie ma w tej kopii: $missingPhotos. Zawiera je pełna kopia (ZIP)."))
        }
        return tables to warnings
    }

    private suspend fun recompute() {
        db.withTransaction {
            val dao = db.workouts()
            dao.completedSessions().forEach { session ->
                val totals = WorkoutRepository.withTotals(session, dao.sessionSets(session.id))
                if (totals != session) dao.updateSession(totals)
            }
            dao.ensureUserData(System.currentTimeMillis())
            dao.refreshLastPerformed()
        }
        records.rebuildAll()
    }

    /** Returns how many workouts were added. Workouts already on the phone are left alone. */
    suspend fun importCsv(text: String, unit: WeightUnit = WeightUnit.KG): Int = withContext(Dispatchers.IO) {
        val file = readCsv(text, unit)
        val added = db.withTransaction {
            val all = (db.exercises().catalog() + db.exercises().all()).distinctBy { it.id }
            val byId = all.associateBy { it.id }.toMutableMap()
            val bySlug = all.filter { it.catalogSlug != null }.associateBy { it.catalogSlug!! }
            val byName = all.associateBy { it.nameEn.fold() }.toMutableMap()
            val now = System.currentTimeMillis()

            val foreign = file.source != CsvSource.GYMTRACKER
            val matcher = if (foreign) ExerciseMatcher(all) else null
            val tracking = if (foreign) file.workouts.flatMap { it.rows }.groupBy({ it.getValue("exercise").fold() }).mapValues { trackingOf(it.value) } else emptyMap()

            suspend fun exerciseFor(row: Map<String, String>): ExerciseEntity {
                val name = row.getValue("exercise")
                return bySlug[row["exercise_slug"]] ?: byId[row["exercise_id"]] ?: byName[name.fold()]
                    ?: matcher?.find(name)?.also { byName[name.fold()] = it }
                    ?: ExerciseEntity(
                        source = "custom", nameEn = name, nameSearch = name.fold(), createdAt = now, updatedAt = now,
                        equipmentSlug = if (foreign) equipmentIn(name) else null, trackingType = (tracking[name.fold()] ?: TrackingType.WEIGHT_REPS).key,
                    ).also {
                        db.exercises().upsert(listOf(it))
                        byId[it.id] = it
                        byName[name.fold()] = it
                    }
            }

            file.workouts.count { group -> importCsvWorkout(group, now, ::exerciseFor) }
        }
        recompute()
        added
    }

    /** What to ask for next time follows from what was written down so far. */
    private fun trackingOf(rows: List<Map<String, String>>): TrackingType {
        fun has(key: String) = rows.any { key in it }
        val weight = has("weight_kg") || has("weight_lb")
        return when {
            has("distance_m") -> TrackingType.DISTANCE_DURATION
            has("duration_seconds") && !has("reps") -> if (weight) TrackingType.WEIGHTED_DURATION else TrackingType.DURATION
            weight || !has("reps") -> TrackingType.WEIGHT_REPS
            else -> TrackingType.BODYWEIGHT_REPS
        }
    }

    private suspend fun importCsvWorkout(group: CsvWorkout, now: Long, exerciseFor: suspend (Map<String, String>) -> ExerciseEntity): Boolean {
        val dao = db.workouts()
        if (group.sessionId != null && dao.session(group.sessionId) != null) return false
        val first = group.rows.first()
        val date = runCatching { LocalDate.parse(first.getValue("date")) }.getOrElse { throw InvalidBackupException(tr("\"${first["date"]}\" is not a date like 2026-01-31.", "\"${first["date"]}\" to nie jest data w formacie 2026-01-31.")) }
        val zone = ZoneId.systemDefault()
        fun timeOf(row: Map<String, String>) = date.atTime(runCatching { LocalTime.parse(row["time"].orEmpty()) }.getOrDefault(LocalTime.NOON)).atZone(zone).toInstant().toEpochMilli()
        val times = group.rows.map(::timeOf)
        val start = times.min()
        val end = maxOf(times.max(), start + (group.durationSeconds ?: 0) * 1000L)
        val session = SessionEntity(
            id = group.sessionId ?: newId(),
            title = first["session_title"]?.ifEmpty { null } ?: tr("Imported workout", "Zaimportowany trening"),
            planNameSnapshot = first["plan"]?.ifEmpty { null },
            planDayNameSnapshot = first["day"]?.ifEmpty { null },
            status = "completed", startedAt = start, finishedAt = end, localDate = date.toString(),
            tzOffsetMinutes = zone.rules.getOffset(java.time.Instant.ofEpochMilli(start)).totalSeconds / 60,
            durationSeconds = ((end - start) / 1000).toInt(),
            notes = first["session_note"]?.ifEmpty { null }, createdAt = now, updatedAt = now,
        )
        dao.insertSession(session)
        val entries = linkedMapOf<String, SessionExerciseEntity>()
        val lastParent = mutableMapOf<String, SetEntity>()
        val notes = group.rows.groupBy({ it.getValue("exercise") }, { it["exercise_note"].orEmpty() }).mapValues { (_, texts) -> texts.filter { it.isNotEmpty() }.distinct().joinToString("\n") }
        val sets = group.rows.mapIndexed { index, row ->
            val exercise = exerciseFor(row)
            val entry = entries.getOrPut(exercise.id) {
                SessionExerciseEntity(
                    sessionId = session.id, exerciseId = exercise.id, exerciseNameSnapshot = exercise.nameEn,
                    sortOrder = entries.size, supersetGroup = row["superset"]?.toIntOrNull(), note = notes[row["exercise"]]?.ifEmpty { null }, createdAt = now, updatedAt = now,
                )
            }
            val type = SetType.of(row["set_type"].orEmpty())
            val parent = lastParent[entry.id].takeIf { type == SetType.DROP }
            val weight = row["weight_kg"]?.let(::csvNumber) ?: row["weight_lb"]?.let(::csvNumber)?.let { WeightUnit.LB.toKg(it) }
            val at = times[index] + index
            SetEntity(
                sessionExerciseId = entry.id, sessionId = session.id, exerciseId = exercise.id,
                setIndex = parent?.setIndex ?: ((lastParent[entry.id]?.setIndex ?: -1) + 1),
                setType = if (type == SetType.DROP && parent == null) SetType.NORMAL.key else type.key,
                parentSetId = parent?.id, weightKg = weight, reps = row["reps"]?.let(::csvNumber)?.toInt(),
                durationSeconds = row["duration_seconds"]?.let(::csvNumber)?.toInt(), distanceM = row["distance_m"]?.let(::csvNumber),
                rpe = row["rpe"]?.let(::csvNumber), isCompleted = true, completedAt = at, performedAt = at,
                note = row["set_note"]?.ifEmpty { null }, createdAt = now + index, updatedAt = now,
            ).also { if (parent == null) lastParent[entry.id] = it }
        }
        dao.upsertExercises(entries.values.toList())
        dao.upsertSets(sets)
        return true
    }

    // endregion
    // region Upgrade from the Expo app

    /** The Expo version kept its database here. Installing this app over it leaves the file in place. */
    private val legacyFile = File(context.filesDir, "SQLite/gymtracker.db")

    suspend fun migrateLegacyDatabase() = withContext(Dispatchers.IO) {
        if (!legacyFile.exists() || settings.internalValue(LEGACY_KEY) == "true") return@withContext
        val bundle = SQLiteDatabase.openDatabase(legacyFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { old ->
            val present = old.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).rows().mapTo(mutableSetOf()) { it["name"] }
            val tables = TABLES.filter { it.name in present }.associate { spec ->
                val order = if (spec.name == "workout_set") " ORDER BY parent_set_id IS NOT NULL" else ""
                spec.name to old.rawQuery("SELECT * FROM `${spec.name}`$order", null).rows()
            }
            val settingRows = if ("app_setting" in present) old.rawQuery("SELECT key, value FROM app_setting", null).rows() else emptyList()
            Bundle(tables, settingRows.associate { it["key"] as String to it["value"] as String })
        }
        import(bundle, replace = false)
        settings.setRaw(LEGACY_KEY, "true")
    }

    private companion object {
        const val LEGACY_KEY = "legacy.migrated"
    }
    // endregion
}
