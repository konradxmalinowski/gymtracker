package com.konradmalinowski.gymtracker

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.konradmalinowski.gymtracker.data.db.CatalogSeeder
import com.konradmalinowski.gymtracker.data.db.GymDatabase
import com.konradmalinowski.gymtracker.data.repo.PhotoStore
import com.konradmalinowski.gymtracker.data.repo.PlanRepository
import com.konradmalinowski.gymtracker.data.repo.RecordRepository
import com.konradmalinowski.gymtracker.data.repo.WorkoutRepository
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import com.konradmalinowski.gymtracker.data.transfer.TABLES
import com.konradmalinowski.gymtracker.data.transfer.TransferRepository
import com.konradmalinowski.gymtracker.data.transfer.decodeBackup
import com.konradmalinowski.gymtracker.data.transfer.rows
import com.konradmalinowski.gymtracker.domain.SetValues
import com.konradmalinowski.gymtracker.domain.WeightUnit
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
    private suspend fun seed() = CatalogSeeder(context, db, settings).seedIfNeeded()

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
        CatalogSeeder(context, db, settings).seedIfNeeded()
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

    private companion object {
        // One DataStore per file per process, so every test shares this context.
        val sharedContext by lazy {
            val app = InstrumentationRegistry.getInstrumentation().targetContext
            Sandbox(app, File(app.cacheDir, "data-test").apply { deleteRecursively() })
        }
    }
}
