package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.data.db.PlanDayRow
import com.konradmalinowski.gymtracker.data.db.ProgressRow
import com.konradmalinowski.gymtracker.data.db.SessionEntity
import com.konradmalinowski.gymtracker.data.repo.improvements
import com.konradmalinowski.gymtracker.data.repo.stalledExercises
import com.konradmalinowski.gymtracker.data.repo.upcomingDay
import com.konradmalinowski.gymtracker.data.settings.DeviceKeys
import com.konradmalinowski.gymtracker.data.settings.SettingKeys
import com.konradmalinowski.gymtracker.data.settings.settingsFrom
import com.konradmalinowski.gymtracker.data.transfer.*
import com.konradmalinowski.gymtracker.domain.*
import com.konradmalinowski.gymtracker.notifications.OPEN_WORKOUT
import com.konradmalinowski.gymtracker.notifications.START_DAY
import com.konradmalinowski.gymtracker.notifications.START_EMPTY
import com.konradmalinowski.gymtracker.widget.widgetContent
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImprovementsTest {
    @get:Rule val folder = TemporaryFolder()
    private val monday = LocalDate.of(2026, 1, 5)

    @Before
    @After
    fun english() {
        AppLanguage.polish = false
    }

    @Test
    fun `warm-up climbs from the bar and never reaches the working weight`() {
        assertEquals(listOf(40.0 to 10, 60.0 to 6, 80.0 to 3), warmupSets(100.0, 20.0, WeightUnit.KG).map { it.weightKg to it.reps })
        assertEquals("light bar work collapses into one step", listOf(20.0), warmupSets(25.0, 20.0, WeightUnit.KG).map { it.weightKg })
        assertEquals(emptyList<SetValues>(), warmupSets(20.0, 20.0, WeightUnit.KG))
        assertEquals(emptyList<SetValues>(), warmupSets(0.0, 0.0, WeightUnit.KG))
        val pounds = warmupSets(WeightUnit.LB.toKg(225.0), WeightUnit.LB.toKg(45.0), WeightUnit.LB).map { WeightUnit.LB.fromKg(it.weightKg!!) }
        pounds.forEach { assertEquals(it.toString(), 0.0, Math.abs(it / WeightUnit.LB.step - Math.round(it / WeightUnit.LB.step)), 1e-6) }
    }

    @Test
    fun `superset sends you to the partner with fewer sets`() {
        fun member(id: String, group: Int?, done: Int, open: Int, at: Long?) = SupersetMember(id, group, done, open, at)
        assertEquals("b", nextInSuperset(listOf(member("a", 1, 1, 2, 10), member("b", 1, 0, 3, null))))
        assertEquals("a", nextInSuperset(listOf(member("a", 1, 1, 2, 10), member("b", 1, 1, 2, 20))))
        assertNull("not a superset", nextInSuperset(listOf(member("a", null, 1, 2, 10), member("b", 1, 0, 3, null))))
        assertNull("all done", nextInSuperset(listOf(member("a", 1, 3, 0, 10), member("b", 1, 3, 0, 20))))
        assertNull(nextInSuperset(emptyList()))
    }

    @Test
    fun `deload lasts seven days and lightens the work`() {
        val until = monday.plusDays(DELOAD_DAYS - 1)
        assertTrue(isDeload(until, monday))
        assertTrue(isDeload(until, until))
        assertFalse(isDeload(until, monday.minusDays(1)))
        assertFalse(isDeload(until, until.plusDays(1)))
        assertFalse(isDeload(null, monday))
        assertEquals(listOf(1, 2, 2, 3, 3), (1..5).map(::deloadSets))
        assertEquals(90.0, deloadWeight(100.0, WeightUnit.KG), 1e-9)
    }

    @Test
    fun `bodyweight exercises grow in reps, then in added load`() {
        fun next(reps: Int, added: Double?, min: Int?, max: Int?) =
            suggestNext(ProgressionInput(listOf(SetValues(added, reps)), min, max, false, false, 2.5, 5.0, isBodyweight = true))
        assertEquals(Suggestion(Advice.ADD_REP, null, 9), next(8, null, 6, 10))
        assertEquals(Suggestion(Advice.INCREASE_WEIGHT, 2.5, 6), next(10, null, 6, 10))
        assertEquals(Suggestion(Advice.INCREASE_WEIGHT, 12.5, 6), next(10, 10.0, 6, 10))
        assertEquals("no goal, no load", Suggestion(Advice.ADD_REP, null, 31), next(30, null, null, null))
    }

    private fun lift(day: Long, kg: Double, exercise: String = "x") =
        ProgressRow(exercise, exercise, "weight_reps", "$exercise$day", monday.plusDays(day).toString(), kg, 5, null)

    @Test
    fun `standing still needs three sessions without a better set`() {
        val today = monday.plusDays(30)
        assertEquals(listOf(3), stalledExercises(listOf(lift(0, 100.0), lift(7, 100.0), lift(14, 95.0), lift(21, 100.0)), today).map { it.sessions })
        assertEquals("still improving", 0, stalledExercises(listOf(lift(0, 90.0), lift(7, 95.0), lift(14, 95.0), lift(21, 97.5)), today).size)
        assertEquals("too few sessions", 0, stalledExercises(listOf(lift(0, 100.0), lift(7, 100.0), lift(14, 100.0)), today).size)
        assertEquals("no longer trained", 0, stalledExercises(listOf(lift(0, 100.0), lift(7, 100.0), lift(14, 95.0), lift(21, 100.0)), today.plusDays(60)).size)
    }

    private fun day(id: String, weekdays: Int = 0, lastDone: LocalDate? = null, exercises: Int = 3) =
        PlanDayRow(id, "p", id, exercises, null, lastDone?.atTime(LocalTime.NOON)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli(), weekdays)

    @Test
    fun `next day follows the calendar when days are pinned and the order when not`() {
        assertEquals("a", upcomingDay(listOf(day("a"), day("b")), monday)!!.day.id)
        assertEquals("b", upcomingDay(listOf(day("a", lastDone = monday.minusDays(2)), day("b")), monday)!!.day.id)
        assertEquals("a", upcomingDay(listOf(day("a", lastDone = monday.minusDays(9)), day("b", lastDone = monday.minusDays(2))), monday)!!.day.id)

        val pinned = listOf(day("mon", 0b1), day("thu", 0b1000))
        assertEquals("mon" to monday, upcomingDay(pinned, monday)!!.let { it.day.id to it.date })
        assertEquals("thu" to monday.plusDays(3), upcomingDay(pinned, monday.plusDays(1))!!.let { it.day.id to it.date })
        assertEquals("trained today already", "thu", upcomingDay(listOf(day("mon", 0b1, monday), day("thu", 0b1000)), monday)!!.day.id)
        assertEquals("only day, done today", monday.plusDays(7), upcomingDay(listOf(day("mon", 0b1, monday)), monday)!!.date)
        assertNull(upcomingDay(emptyList(), monday))
    }

    @Test
    fun `widget offers what can be started`() {
        val active = SessionEntity(id = "s", title = "Push", startedAt = 0, localDate = "2026-01-05", tzOffsetMinutes = 0, createdAt = 0, updatedAt = 0)
        assertEquals(OPEN_WORKOUT, widgetContent(active, listOf(day("a")), monday).destination)
        assertEquals(START_DAY + "a", widgetContent(null, listOf(day("a")), monday).destination)
        assertEquals("Next workout, today", widgetContent(null, listOf(day("a", 0b1)), monday).label)
        assertEquals(START_EMPTY, widgetContent(null, emptyList(), monday).destination)
        assertEquals("a day without exercises cannot be started", START_EMPTY, widgetContent(null, listOf(day("a", exercises = 0)), monday).destination)
        AppLanguage.polish = true
        assertEquals("3 ćwiczenia", widgetContent(null, listOf(day("a")), monday).detail)
    }

    @Test
    fun `plan file round trips and refuses anything else`() {
        val plan = PlanFile(
            name = "PPL", description = "x",
            days = listOf(PlanFileDay("Push", "slow", 0b101, listOf(PlanFileExercise("bench", "Bench", 3, 5, 8, 8.5, 120, 1, "arch"), PlanFileExercise(null, "Garage press", custom = PlanFileCustom(primaryMuscles = listOf("chest")))))),
        )
        assertEquals(plan, decodePlan(encodePlan(plan)))
        listOf("", "[]", "{}", "{\"format\":\"gymtracker.backup\",\"name\":\"x\"}", "{\"format\":\"gymtracker.plan\",\"version\":99,\"name\":\"x\"}")
            .forEach { text -> assertThrows(text, InvalidBackupException::class.java) { decodePlan(text) } }
    }

    @Test
    fun `archive carries images and ignores paths that leave the folder`() {
        val photo = folder.newFile("a.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val avatar = folder.newFile("me.jpg").apply { writeBytes(byteArrayOf(4)) }
        val bytes = ByteArrayOutputStream().also { writeArchive(it, "{\"zażółć\":1}", listOf(photo), listOf(avatar)) }.toByteArray()
        assertTrue(isZip(bytes))
        assertFalse(isZip("{\"a\"".toByteArray()))
        val out = folder.newFolder("out")
        assertEquals("{\"zażółć\":1}", readArchive(bytes.inputStream(), out))
        assertArrayEquals(byteArrayOf(1, 2, 3), File(out, "photos/a.jpg").readBytes())
        assertArrayEquals(byteArrayOf(4), File(out, "avatars/me.jpg").readBytes())

        val hostile = ByteArrayOutputStream().also { raw ->
            ZipOutputStream(raw).use { zip ->
                for (name in listOf("photos/../../evil.jpg", "../evil.jpg", "photos/..", "other/x.jpg")) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(1)
                }
            }
        }.toByteArray()
        val safe = folder.newFolder("safe", "staging")
        assertNull("no backup inside", readArchive(hostile.inputStream(), safe))
        assertEquals(0, safe.walk().count { it.isFile })
        assertFalse(File(safe.parentFile, "evil.jpg").exists())
        assertFalse(File(folder.root, "evil.jpg").exists())
    }

    @Test
    fun `only this app's oldest copies are cleaned up`() {
        val own = (1..10).map { "gymtracker-auto-2026-01-%02d.zip".format(it) }
        assertEquals(setOf(own[0], own[1]), outdatedBackups(own + listOf("gymtracker-2025-01-01.zip", "taxes.zip")).toSet())
        assertEquals(emptyList<String>(), outdatedBackups(own.take(8)))
    }

    @Test
    fun `goals travel in a backup and phone settings do not`() {
        val goal = mapOf("id" to "t", "exercise_id" to "x", "metric" to null, "value" to 120.0, "created_at" to 1L, "updated_at" to 1L, "deleted_at" to null)
        val restored = decodeBackup(encodeBackup(Bundle(mapOf("target" to listOf(goal))), "2.1.0", 5)).tables.getValue("target").single()
        assertEquals(goal.filterValues { it != null }, restored.filterValues { it != null })
        listOf(DeviceKeys.BACKUP_FOLDER, DeviceKeys.BACKUP_LAST, DeviceKeys.HEALTH_WRITE, DeviceKeys.HEALTH_WEIGHT, DeviceKeys.HEALTH_LAST_WRITE).forEach { assertFalse(it, it in SettingKeys.all) }
        val settings = settingsFrom(mapOf(DeviceKeys.BACKUP_FOLDER to "\"\"", DeviceKeys.BACKUP_LAST to "\"2026-01-05\"", DeviceKeys.HEALTH_WRITE to "true"))
        assertNull(settings.backupFolder)
        assertEquals(monday, settings.backupLast)
        assertTrue(settings.healthWrite)
    }

    @Test
    fun `import preview leaves out deleted and discarded entries`() {
        val tables = mapOf(
            "workout_session" to listOf(mapOf("id" to "s1", "status" to "completed", "plan_day_id" to "d1"), mapOf("id" to "s2", "status" to "discarded")),
            "session_exercise" to listOf(mapOf("id" to "e1", "session_id" to "s1"), mapOf("id" to "e2", "session_id" to "s2")),
            "workout_set" to listOf(mapOf("id" to "x1", "session_exercise_id" to "e1"), mapOf("id" to "x2", "session_exercise_id" to "e2")),
            "plan" to listOf(mapOf("id" to "p1", "deleted_at" to 5L)),
            "plan_day" to listOf(mapOf("id" to "d1", "plan_id" to "p1")),
        )
        assertTrue(tables.keys.all { name -> TABLES.any { it.name == name } })
        assertEquals("a workout outlives its deleted plan", setOf("s2", "e2", "x2", "p1", "d1"), hiddenIds(tables))
    }

    @Test
    fun `polish plurals`() {
        AppLanguage.polish = true
        assertEquals(listOf("1 seria", "2 serie", "5 serii", "12 serii", "22 serie", "112 serii"), listOf(1, 2, 5, 12, 22, 112).map { count(it, Noun.SET) })
    }

    @Test
    fun `an improvement beats everything logged before the period`() {
        val from = monday.plusDays(14)
        val rows = listOf(lift(0, 100.0), lift(7, 90.0), lift(14, 95.0), lift(21, 105.0), lift(0, 50.0, "y"), lift(14, 50.0, "y"))
        val found = improvements(rows, from).single()
        assertEquals("x", found.exerciseId)
        assertEquals(100.0, found.before.weightKg)
        assertEquals(105.0, found.now.weightKg)
        assertEquals(monday.plusDays(21), found.date)
        assertEquals("best is older than the period", 0, improvements(rows.take(3), from).size)
    }

    @Test
    fun `an exercise new in the period is measured against its first workout`() {
        val rows = listOf(lift(14, 40.0), lift(21, 45.0), lift(14, 60.0, "once"))
        assertEquals(listOf("x" to 40.0), improvements(rows, monday.plusDays(10)).map { it.exerciseId to it.before.weightKg })
        assertEquals("all time", listOf("x"), improvements(rows, null).map { it.exerciseId })
    }
}
