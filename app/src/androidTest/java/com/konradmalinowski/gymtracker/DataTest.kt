package com.konradmalinowski.gymtracker

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.konradmalinowski.gymtracker.data.db.CatalogSeeder
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.db.MIGRATIONS
import com.konradmalinowski.gymtracker.data.db.PhotoEntity
import com.konradmalinowski.gymtracker.data.db.ProfileEntity
import com.konradmalinowski.gymtracker.data.db.GoalEntity
import com.konradmalinowski.gymtracker.data.repo.GOAL_BOOLEAN
import com.konradmalinowski.gymtracker.data.repo.GoalRepository
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.data.repo.PlanRepository
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.repo.ReminderPlan
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.settings.SettingKeys
import com.konradmalinowski.gymtracker.data.settings.DeviceKeys
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.data.transfer.ImportFile
import com.konradmalinowski.gymtracker.data.transfer.PlanFile
import com.konradmalinowski.gymtracker.data.transfer.PlanFileDay
import com.konradmalinowski.gymtracker.data.transfer.PlanFileExercise
import com.konradmalinowski.gymtracker.data.transfer.TABLES
import com.konradmalinowski.gymtracker.data.transfer.TransferRepository
import com.konradmalinowski.gymtracker.data.transfer.decodeBackup
import com.konradmalinowski.gymtracker.data.transfer.decodePlan
import com.konradmalinowski.gymtracker.data.transfer.encodePlan
import com.konradmalinowski.gymtracker.data.transfer.rows
import com.konradmalinowski.gymtracker.domain.SetValues
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.readyPlans
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on throwaway storage, so the data of an installed app is never touched. */
@RunWith(AndroidJUnit4::class)
class DataTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private class Sandbox(base: Context, val folder: File) : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this
        override fun getFilesDir() = folder.apply { mkdirs() }
        override fun getCacheDir() = File(folder, "cache").apply { mkdirs() }
    }

    private lateinit var context: Sandbox
    private lateinit var db: GymDatabase

    @Before
    fun open() {
        context = sharedContext
        context.filesDir.listFiles().orEmpty().filter { it.name != "datastore" }.forEach { it.deleteRecursively() }
        db = Room.inMemoryDatabaseBuilder(context, GymDatabase::class.java).build()
        runBlocking { settings.setAll(mapOf("legacy.migrated" to "false", "catalog.version" to "0", "units.weight" to "\"kg\"")) }
    }

    @After
    fun close() = db.close()

    private val settings by lazy { SettingsRepository(context) }
    private val records by lazy { RecordRepository(db, settings) }
    private val workouts by lazy { WorkoutRepository(db, settings, records) }
    private val transfer by lazy { TransferRepository(context, db, settings, records, PhotoStore(context)) }
    private suspend fun seed() = CatalogSeeder(context, db, settings, RecordRepository(db, settings)).seedIfNeeded()

    private fun count(table: String, where: String = "1") =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) AS n FROM `$table` WHERE $where").rows().single()["n"] as Long

    private fun assertIntact() {
        assertEquals(emptyList<Any>(), db.openHelper.readableDatabase.query("PRAGMA foreign_key_check").rows())
    }

    private fun createExpoDatabase() {
        val file = File(context.filesDir, "SQLite/gymtracker.db").apply { parentFile!!.mkdirs() }
        val schema = instrumentation.context.assets.open("expo-schema.sql").bufferedReader().readText()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            schema.lines().joinToString("\n") { it.substringBefore("--") }.split(";").map { it.trim() }
                .filter { it.startsWith("CREATE") && "VIRTUAL" !in it }.forEach { old.execSQL(it) }
            fun insert(table: String, vararg values: Any?) {
                old.execSQL("INSERT INTO $table VALUES (${values.joinToString { "?" }})", values)
            }
            insert("user_profile", "local", "Kasia", null, "1995-05-05", "female", 1, 1)
            insert("app_setting", "units.weight", "\"lb\"", 1)
            for ((id, slug, name) in listOf(Triple("old-bench", "barbell-bench-press-medium-grip", "Bench"), Triple("mine", null, "Garage press"))) {
                insert("exercise", id, if (slug == null) "custom" else "catalog", slug, name, null, name.lowercase(), "[]", null, null, null, null, null, "chest", "weight_reps", "[]", "[]", 1, 1, null)
            }
            insert("exercise_user_data", "old-bench", 1, 5, "elbows in", 120, null, null, 1, 1)
            insert("plan", "p", "PPL", null, null, 1, 0, 1, 1, null)
            insert("plan_day", "d", "p", "Push", null, 0, 1, 1, null)
            insert("plan_day_exercise", "pe", "d", "old-bench", 0, 3, 8, 12, null, null, null, null, 1, 1, null)
            insert("workout_session", "s", "p", "d", "PPL", "Push", "Push", "completed", 1000, 61000, "2026-01-02", 60, 60, 0, 1.0, 1, 1, null, "good", 1, 1, null)
            insert("session_exercise", "e", "s", "old-bench", "Bench", 0, null, null, null, 1, 1, null)
            insert("session_exercise", "e2", "s", "mine", "Garage press", 1, null, null, null, 1, 1, null)
            insert("workout_set", "a-drop", "e", "s", "old-bench", 0, "normal", null, 100.0, 5, null, null, 8.5, 1, 3000, 3000, null, 1, 1, null)
            insert("workout_set", "0-child", "e", "s", "old-bench", 0, "drop", "a-drop", 60.0, 10, null, null, null, 1, 4000, 4000, null, 2, 1, null)
            insert("workout_set", "c", "e2", "s", "mine", 0, "normal", null, 40.0, 10, null, null, null, 1, 5000, 5000, null, 3, 1, null)
            insert("body_metric_entry", "m", "sleep_hours", 7.5, 1, "2026-01-02", null, 1, 1, null)
            insert("daily_goal", "g", "Water", null, "counter", 8.0, "glasses", 127, 1, 0, 1, 1, null)
            insert("daily_goal_entry", "ge", "g", "2026-01-02", 6.0, 1, 1)
            insert("daily_reminder", "r", "g", "Drink", null, 1, "interval", null, 120, 127, 1, 1, null)
            insert("daily_reminder_response", "rr", "r", "2026-01-02", "done", 9, 1)
        }
    }

    @Test
    fun upgradeFromExpoKeepsEverything() = runBlocking {
        createExpoDatabase()
        transfer.migrateLegacyDatabase()
        seed()

        assertEquals("Kasia", db.profile().get()!!.nickname)
        assertEquals(WeightUnit.LB, settings.current().weightUnit)
        for ((table, rows) in mapOf("plan" to 1, "plan_day" to 1, "plan_day_exercise" to 1, "workout_session" to 1, "session_exercise" to 2, "workout_set" to 3, "body_metric_entry" to 1, "daily_goal" to 1, "daily_goal_entry" to 1, "daily_reminder" to 1, "daily_reminder_response" to 1)) {
            assertEquals(table, rows.toLong(), count(table))
        }
        assertEquals(1500.0, db.workouts().session("s")!!.totalVolumeKg!!, 0.0)
        assertEquals("elbows in", db.exercises().userData("old-bench")!!.note)
        // The catalog refreshes the exercise in place instead of adding a twin.
        assertEquals(1L, count("exercise", "catalog_slug = 'barbell-bench-press-medium-grip'"))
        assertEquals("Barbell Bench Press - Medium Grip", db.exercises().find("old-bench")!!.nameEn)
        assertEquals(100.0, db.records().current("old-bench").single { it.recordType == "max_weight" }.value, 0.0)
        assertIntact()

        transfer.migrateLegacyDatabase()
        assertEquals(3L, count("workout_set"))
        assertTrue(File(context.filesDir, "SQLite/gymtracker.db").exists())
    }

    private suspend fun trainOnce(): String {
        val plans = PlanRepository(db)
        val plan = plans.create("PPL", "")
        val day = plans.addDay(plan, "Push")
        val ids = db.exercises().catalog().filter { it.trackingType == "weight_reps" }.take(2).map { it.id }
        plans.addExercises(day, ids)
        val session = workouts.startFromPlanDay(day)
        val sets = db.workouts().sessionSets(session).filter { it.exerciseId == ids[0] }
        workouts.completeSet(sets[0].id, SetValues(100.0, 5))
        workouts.completeSet(sets[1].id, SetValues(105.0, 5, rpe = 9.0))
        workouts.finish(session)
        return session
    }

    @Test
    fun finishKeepsOnlyWorkThatWasDone() = runBlocking {
        seed()
        val id = trainOnce()
        val session = db.workouts().session(id)!!
        assertEquals("completed", session.status)
        assertEquals(1025.0, session.totalVolumeKg!!, 0.0)
        assertEquals(2, session.totalSets)
        assertEquals(1, db.workouts().exercises(id).size)
        assertNull(workouts.activeSession())
        assertIntact()
    }

    @Test
    fun deletingTheBestSetHandsTheRecordBack() = runBlocking {
        seed()
        val id = trainOnce()
        val best = db.workouts().sessionSets(id).maxBy { it.weightKg!! }
        fun record() = runBlocking { db.records().current(best.exerciseId).single { it.recordType == "max_weight" }.value }
        assertEquals(105.0, record(), 0.0)
        val at = workouts.deleteSet(best.id)
        assertEquals(100.0, record(), 0.0)
        assertEquals(500.0, db.workouts().session(id)!!.totalVolumeKg!!, 0.0)
        workouts.restoreSet(best.id, at)
        assertEquals(105.0, record(), 0.0)
    }

    @Test
    fun deletedWorkoutsWaitForHealthConnect() = runBlocking {
        seed()
        settings.clearHealthDeletes(settings.healthDeleted())
        settings.setRaw(DeviceKeys.HEALTH_LAST_WRITE, "1")
        val first = trainOnce()
        workouts.delete(first)
        assertEquals(setOf(first), settings.healthDeleted())

        val second = trainOnce()
        transfer.import(decodeBackup(transfer.exportJson()), replace = true)
        assertEquals(setOf(first, second), settings.healthDeleted())
        assertEquals("0", settings.internalValue(DeviceKeys.HEALTH_LAST_WRITE))
        settings.clearHealthDeletes(setOf(first))
        assertEquals(setOf(second), settings.healthDeleted())
    }

    @Test
    fun backupRestoresOnAnotherPhone() = runBlocking {
        seed()
        trainOnce()
        val user = TABLES.map { it.name } - setOf("exercise", "exercise_muscle")
        val before = user.associateWith { count(it) }
        val backup = decodeBackup(transfer.exportJson())

        // A fresh install seeds the catalog with other ids; the import has to find exercises by slug.
        db.close()
        db = Room.inMemoryDatabaseBuilder(context, GymDatabase::class.java).build()
        val target = TransferRepository(context, db, settings, RecordRepository(db, settings), PhotoStore(context))
        CatalogSeeder(context, db, settings, RecordRepository(db, settings)).seedIfNeeded()
        val catalog = count("exercise")
        assertEquals(emptyList<String>(), target.import(backup, replace = false))
        assertEquals(before, user.associateWith { count(it) })
        assertEquals(catalog, count("exercise"))
        assertTrue(count("personal_record") > 0)
        assertIntact()

        val again = target.preview(backup, replace = false)
        assertTrue(again.counts.all { it.create == 0 && it.update == 0 })
        target.import(backup, replace = true)
        assertEquals(before, user.associateWith { count(it) })
        assertEquals(1, File(context.filesDir, "exports").listFiles()!!.size)
        assertIntact()
    }

    /** One damaged entry used to turn away the whole file. */
    @Test
    fun rowsWithoutTheirParentAreLeftOut() = runBlocking {
        seed()
        trainOnce()
        val backup = decodeBackup(transfer.exportJson())
        val set = backup.tables.getValue("workout_set").first()
        val session = backup.tables.getValue("workout_session").single()
        val damaged = backup.copy(
            tables = backup.tables + mapOf(
                "workout_set" to backup.tables.getValue("workout_set") + (set + mapOf("id" to "orphan", "session_exercise_id" to "gone")),
                "workout_session" to listOf(session + mapOf("plan_id" to "gone", "plan_day_id" to "gone")),
                "daily_goal_entry" to listOf(mapOf("id" to "entry", "goal_id" to "gone", "local_date" to "2026-01-02", "progress_value" to 1L, "created_at" to 1L, "updated_at" to 1L)),
            ),
        )
        val sets = count("workout_set")
        assertEquals(1, transfer.import(damaged, replace = true).size)
        assertEquals("a workout only loses its link to a missing plan", 1L, count("workout_session", "plan_id IS NULL"))
        assertEquals(sets, count("workout_set"))
        assertEquals(0L, count("daily_goal_entry"))
        assertIntact()
    }

    @Test
    fun csvRoundTrip() = runBlocking {
        seed()
        val id = trainOnce()
        val csv = transfer.exportCsv()
        assertEquals("a workout already here is left alone", 0, transfer.importCsv(csv))
        workouts.delete(id)
        db.openHelper.writableDatabase.execSQL("DELETE FROM workout_session")
        assertEquals(1, transfer.importCsv(csv))
        assertEquals(1025.0, db.workouts().session(id)!!.totalVolumeKg!!, 0.0)
        assertNotNull(db.workouts().sessionSets(id).single { it.rpe == 9.0 })
        assertIntact()
    }

    @Test
    fun workoutsFromHevyArrive() = runBlocking {
        seed()
        val csv = """title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe
Push,"28 Mar 2025, 17:29","28 Mar 2025, 18:34",Felt strong,Bench Press (Barbell),0,Pause,0,warmup,40,10,,,
Push,"28 Mar 2025, 17:29","28 Mar 2025, 18:34",Felt strong,Bench Press (Barbell),0,Pause,1,normal,82.5,5,,,8.5
Push,"28 Mar 2025, 17:29","28 Mar 2025, 18:34",Felt strong,Handstand On Unicycle,0,,0,normal,,,,45,
"""
        assertEquals(1, transfer.importCsv(csv))
        assertEquals("the same file adds nothing twice", 0, transfer.importCsv(csv))
        val session = db.openHelper.readableDatabase.query("SELECT * FROM workout_session").rows().single()
        assertEquals(65 * 60_000L, session["finished_at"] as Long - session["started_at"] as Long)
        assertEquals("Felt strong", session["notes"])
        assertEquals("the warm-up stays out of volume", 412.5, session["total_volume_kg"] as Double, 0.0)
        assertEquals("the bench press is the library's own", 1L, count("exercise", "catalog_slug = 'barbell-bench-press-medium-grip' AND id IN (SELECT exercise_id FROM session_exercise)"))
        assertEquals("an unknown exercise is created", 1L, count("exercise", "source = 'custom' AND tracking_type = 'duration'"))
        assertEquals(2L, count("session_exercise", "superset_group IS NOT NULL"))
        assertIntact()
    }

    @Test
    fun strongWeightsFollowTheChosenUnit() = runBlocking {
        seed()
        val csv = "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE\n2024-03-04 18:05:32,\"Push\",1h 5m,\"Bench Press (Barbell)\",1,100,8,0,0,\"\",\"\",8\n"
        val file = File(context.filesDir, "strong.csv").apply { writeText(csv) }
        assertTrue((transfer.open(Uri.fromFile(file)) as ImportFile.Csv).file.unitMissing)
        assertEquals(1, transfer.importCsv(csv, WeightUnit.LB))
        assertEquals(1L, count("workout_set", "abs(weight_kg - 45.359237) < 0.001 AND reps = 8"))
        assertIntact()
    }

    @Test
    fun migrationFromVersionOneKeepsWorkouts() = runBlocking {
        val file = context.getDatabasePath("migration-test.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.deleteDatabase(file)
        val schema = Json.parseToJsonElement(instrumentation.context.assets.open("com.konradmalinowski.gymtracker.data.db.GymDatabase/1.json").bufferedReader().readText()).jsonObject.getValue("database").jsonObject
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            fun run(owner: JsonObject, name: String) = old.execSQL(owner.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", name).replace("\${VIEW_NAME}", name))
            for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.getValue("tableName").jsonPrimitive.content
                run(entity, table)
                entity["indices"]?.jsonArray?.forEach { run(it.jsonObject, table) }
            }
            schema.getValue("views").jsonArray.map { it.jsonObject }.forEach { run(it, it.getValue("viewName").jsonPrimitive.content) }
            schema.getValue("setupQueries").jsonArray.forEach { old.execSQL(it.jsonPrimitive.content) }
            old.execSQL("INSERT INTO workout_session (id, title, status, started_at, finished_at, local_date, tz_offset_minutes, paused_ms, created_at, updated_at) VALUES ('s', 'Push', 'completed', 1, 2, '2026-01-02', 0, 0, 1, 1)")
            old.execSQL("INSERT INTO plan (id, name, is_active, sort_order, created_at, updated_at) VALUES ('p', 'PPL', 1, 0, 1, 1)")
            old.execSQL("INSERT INTO plan_day (id, plan_id, name, sort_order, created_at, updated_at) VALUES ('d', 'p', 'Push', 0, 1, 1)")
            old.version = 1
        }
        db.close()
        // Room compares the migrated tables with the current entities and fails on any difference.
        db = Room.databaseBuilder(context, GymDatabase::class.java, file.path).addMigrations(*MIGRATIONS).build()
        assertEquals("Push", db.workouts().session("s")!!.title)
        assertEquals(false, db.workouts().session("s")!!.isDeload)
        assertEquals(0, db.plans().day("d")!!.weekdays)
        seed()
        assertTrue(count("exercise", "name_pl IS NOT NULL") > 800)
        assertIntact()
    }

    @Test
    fun fullBackupBringsPhotosBack() = runBlocking {
        seed()
        trainOnce()
        val store = PhotoStore(context)
        store.photo("a.jpg").writeBytes(byteArrayOf(1, 2, 3))
        store.photo("a-thumb.jpg").writeBytes(byteArrayOf(4))
        store.avatar("me.jpg").writeBytes(byteArrayOf(5))
        db.body().upsertPhoto(PhotoEntity(fileName = "a.jpg", thumbName = "a-thumb.jpg", pose = "front", takenAt = 1, localDate = "2026-01-02", width = 1, height = 1, byteSize = 3, createdAt = 1, updatedAt = 1))
        db.profile().upsert(ProfileEntity(nickname = "Kasia", avatarFileName = "me.jpg", createdAt = 1, updatedAt = 1))
        val zip = File(context.filesDir, "full.zip")
        transfer.writeZip(Uri.fromFile(zip))

        db.close()
        store.photo("a.jpg").delete()
        store.photo("a-thumb.jpg").delete()
        store.avatar("me.jpg").delete()
        db = Room.inMemoryDatabaseBuilder(context, GymDatabase::class.java).build()
        val target = TransferRepository(context, db, settings, RecordRepository(db, settings), store)
        seed()
        val file = target.open(Uri.fromFile(zip)) as ImportFile.Backup
        assertEquals(emptyList<String>(), target.preview(file.bundle, false).warnings)
        assertFalse("a preview changes nothing", store.photo("a.jpg").exists())
        target.import(file.bundle, false)
        assertEquals(1L, count("progress_photo"))
        assertEquals(3L, store.photo("a.jpg").length())
        assertTrue(store.photo("a-thumb.jpg").exists() && store.avatar("me.jpg").exists())
        assertEquals("me.jpg", db.profile().get()!!.avatarFileName)
        assertIntact()
    }

    @Test
    fun readyPlansAndPlanFilesArriveComplete() = runBlocking {
        seed()
        val plans = PlanRepository(db)
        for (ready in readyPlans()) {
            val id = plans.addReady(ready)!!
            val days = db.plans().days(id)
            assertEquals(ready.days.map { it.exercises.size }, days.map { db.plans().dayExercises(it.id).size })
            assertEquals(ready.days.map { it.weekdays }, days.map { it.weekdays })
            val shown = db.plans().observeDays(id).first()
            assertEquals("listed in plan order", days.map { day -> db.plans().observeDayExercises(day.id).first().joinToString { it.name } }, shown.map { it.exerciseNames })
            val file = decodePlan(encodePlan(plans.toFile(id)!!))
            assertEquals(file, plans.toFile(plans.addFile(file)))
        }
        val custom = PlanFile(name = "Mine", days = listOf(PlanFileDay("A", exercises = listOf(PlanFileExercise(null, "Garage press", 3), PlanFileExercise(null, "Garage press", 1)))))
        plans.addFile(custom)
        assertEquals(1L, count("exercise", "source = 'custom'"))
        assertIntact()
    }

    @Test
    fun workoutCanBeRepeatedSwappedAndLightened() = runBlocking {
        seed()
        val first = trainOnce()
        val again = workouts.repeat(first)!!
        assertEquals(listOf(100.0, 105.0), db.workouts().sessionSets(again).sortedBy { it.setIndex }.map { it.weightKg })
        assertNull("one workout at a time", workouts.repeat(first))

        val entry = db.workouts().exercises(again).single()
        val open = db.workouts().exerciseSets(entry.id).minBy { it.setIndex }
        workouts.completeSet(open.id, SetValues(100.0, 5))
        val other = db.exercises().catalog().first { it.trackingType == "weight_reps" && it.id != entry.exerciseId }
        workouts.swapExercise(entry.id, other.id)
        val entries = db.workouts().exercises(again).sortedBy { it.sortOrder }
        assertEquals("ticked work stays", listOf(entry.exerciseId, other.id), entries.map { it.exerciseId })
        assertEquals(listOf(1, 1), entries.map { db.workouts().exerciseSets(it.id).size })
        workouts.finish(again)

        settings.set(SettingKeys.DELOAD_UNTIL, LocalDate.now().toString())
        val light = workouts.repeat(first)!!
        settings.set(SettingKeys.DELOAD_UNTIL, "")
        assertTrue(db.workouts().session(light)!!.isDeload)
        assertTrue(db.workouts().sessionSets(light).all { it.weightKg!! <= 95.0 })
        val warm = workouts.addWarmup(db.workouts().exercises(light).single().id)
        assertNotNull(warm)
        assertEquals(3, db.workouts().sessionSets(light).count { it.setType == "warmup" })
        assertIntact()
    }

    @Test
    fun healthConnectSeesFinishedAndDiscardedWorkoutsOnce() = runBlocking {
        seed()
        val id = trainOnce()
        val changed = db.workouts().changedSince(0)
        assertEquals(listOf(id), changed.map { it.id })
        assertEquals(0, db.workouts().changedSince(changed.maxOf { it.updatedAt }).size)
        val running = workouts.startEmpty()
        assertEquals("a running workout waits", listOf(id), db.workouts().changedSince(0).map { it.id })
        workouts.discard(running)
        assertEquals(2, db.workouts().changedSince(0).size)
    }

    @Test
    fun remindersFollowTheirGoal() = runBlocking {
        val goals = GoalRepository(db)
        val goal = GoalEntity(name = "Water", icon = "cup", goalType = GOAL_BOOLEAN, activeWeekdays = 127, createdAt = 1, updatedAt = 1)
        val made = goals.saveGoal(goal, ReminderPlan("scheduled", "18:00", null)).single()
        assertEquals(listOf("Water", goal.id, "18:00", 127), listOf(made.name, made.goalId, made.timeOfDay, made.activeWeekdays))

        val own = made.copy(id = "own", name = "Second glass")
        goals.saveReminder(own)
        goals.saveGoal(goal.copy(name = "Drink", activeWeekdays = 3), ReminderPlan("interval", null, 60))
        val changed = goals.remindersOf(goal.id).associateBy { it.id }
        assertEquals("edited, not added again", 2, changed.size)
        assertEquals(listOf("Drink", "interval", 60, 3), changed.getValue(made.id).let { listOf(it.name, it.reminderType, it.intervalMinutes, it.activeWeekdays) })
        assertEquals("Second glass", changed.getValue("own").name)

        assertTrue(goals.saveGoal(goal, null).none { it.isEnabled })
        assertEquals("a goal without a reminder gets none", 0, goals.saveGoal(goal.copy(id = "quiet"), null).size)
        assertEquals(2, goals.deleteGoal(goal).size)
        assertEquals(0, goals.allReminders().size)
    }

    private companion object {
        // One DataStore per file per process, so every test shares this context.
        val sharedContext by lazy {
            val app = InstrumentationRegistry.getInstrumentation().targetContext
            Sandbox(app, File(app.cacheDir, "data-test").apply { deleteRecursively() })
        }
    }
}
