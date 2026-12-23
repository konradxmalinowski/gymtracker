package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.data.db.ExerciseEntity
import com.konradmalinowski.gymtracker.data.transfer.*
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.fold
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class OtherAppsTest {
    private val zone = ZoneId.of("Europe/Warsaw")

    @Test
    fun `hevy export becomes workouts`() {
        val file = readCsv(HEVY, zone = zone)
        assertEquals(CsvSource.HEVY, file.source)
        assertFalse(file.unitMissing)
        val (push, run) = file.workouts
        assertEquals(3900, push.durationSeconds)
        assertEquals(listOf("warmup", "normal", "drop"), push.rows.map { it["set_type"] })
        assertEquals(mapOf("date" to "2025-03-28", "time" to "17:29", "weight_kg" to "82.5", "reps" to "5.0", "rpe" to "8.5"), push.rows[1].filterKeys { it in setOf("date", "time", "weight_kg", "reps", "rpe") })
        assertEquals("Felt strong, slept well", push.rows[0]["session_note"])
        assertEquals("5000.0", run.rows.single()["distance_m"])
        assertEquals("1500.0", run.rows.single()["duration_seconds"])
        assertNull(run.rows.single()["reps"])
    }

    @Test
    fun `older strong export asks for the unit`() {
        val file = readCsv(STRONG_OLD, WeightUnit.LB, zone)
        assertEquals(CsvSource.STRONG, file.source)
        assertTrue(file.unitMissing)
        val push = file.workouts.first()
        assertEquals(3900, push.durationSeconds)
        assertEquals("the rest timer row is not a set", listOf("warmup", "normal", "failure"), push.rows.map { it["set_type"] })
        assertEquals("135.0", push.rows[1]["weight_lb"])
        val pull = file.workouts[1].rows
        assertEquals(listOf("assisted", "40.0"), listOf(pull[0]["set_type"], pull[0]["weight_lb"]))
        assertEquals("distance follows the pounds", 3.1 * 1609.344, pull[1].getValue("distance_m").toDouble(), .001)
    }

    @Test
    fun `newer strong export names its units`() {
        val file = readCsv(STRONG_NEW, WeightUnit.LB, zone)
        assertFalse(file.unitMissing)
        val rows = file.workouts.single().rows
        assertEquals("82.5", rows[0]["weight_kg"])
        assertEquals("400.0", rows[1]["distance_m"])
        assertEquals(2700, file.workouts.single().durationSeconds)
    }

    @Test
    fun `the same workout keeps its id in a later export`() {
        val once = readCsv(HEVY, zone = zone).workouts.map { it.sessionId }
        assertEquals(once, readCsv(HEVY, zone = zone).workouts.map { it.sessionId })
        assertEquals(2, once.distinct().size)
    }

    @Test
    fun `dates are read in many forms`() {
        val expected = LocalDateTime.of(2025, 10, 1, 19, 5)
        for (text in listOf("1 Oct 2025, 19:05", "01 Okt. 2025, 19:05", "1 paź 2025, 19:05", "1 października 2025, 19:05", "Oct 1, 2025, 7:05 PM", "2025-10-01 19:05:00", "2025-10-01T17:05:00Z")) {
            assertEquals(text, expected, parseMoment(text, zone))
        }
        assertThrows(InvalidBackupException::class.java) { parseMoment("yesterday", zone) }
    }

    @Test
    fun `semicolon files saved by a spreadsheet are read`() {
        val row = readCsv("date;exercise;weight_kg\n2026-01-02;Squat;82,5\n").workouts.single().rows.single()
        assertEquals(82.5, csvNumber(row.getValue("weight_kg"))!!, 0.0)
    }

    @Test
    fun `names from other apps find the right exercise`() {
        val matcher = ExerciseMatcher(catalogue)
        val expected = mapOf(
            "Bench Press (Barbell)" to "barbell-bench-press-medium-grip", "Bench Press (Dumbbell)" to "dumbbell-bench-press",
            "Squat (Barbell)" to "barbell-squat", "Squat (Smith Machine)" to "smith-machine-squat", "Deadlift (Barbell)" to "barbell-deadlift",
            "Lat Pulldown (Cable)" to "lat-pulldown", "Pull Up" to "pullups", "Pull Up (Weighted)" to "weighted-pull-ups", "Lunge (Dumbbell)" to "dumbbell-lunges",
            "Leg Extension (Machine)" to "leg-extensions", "Triceps Rope Pushdown" to "triceps-pushdown-rope-attachment",
            "Front Squat (Barbell)" to "front-barbell-squat", "Chest Fly (Dumbbell)" to "dumbbell-chest-fly",
        )
        assertEquals(expected, expected.mapValues { matcher.find(it.key)?.catalogSlug })
        for (own in listOf("Romanian Deadlift (Dumbbell)", "Knees to Elbows", "Goblet Cycle Squat", "Bench Press (Rubber Duck)")) assertNull(own, matcher.find(own))
    }

    @Test
    fun `every hand made match points at an existing exercise`() {
        val matcher = ExerciseMatcher(catalogue)
        val slugs = catalogue.mapTo(mutableSetOf()) { it.catalogSlug }
        assertEquals(emptyList<String>(), ExerciseMatcher.SAME_AS.filter { it.value.isNotEmpty() && it.value !in slugs }.map { it.toString() })
        assertTrue(ExerciseMatcher.SAME_AS.keys.all { it == it.fold() })
        assertNotNull(matcher.find("Treadmill"))
    }

    private companion object {
        val catalogue: List<ExerciseEntity> by lazy {
            Json.parseToJsonElement(File("src/main/assets/exercises.catalog.json").readText()).jsonObject.getValue("exercises").jsonArray.map { it.jsonObject }.map {
                fun text(key: String) = it[key]?.jsonPrimitive?.contentOrNull
                ExerciseEntity(
                    source = "catalog", catalogSlug = text("catalogSlug"), nameEn = text("nameEn")!!, nameSearch = "", aliases = it["aliases"].toString(),
                    equipmentSlug = text("equipmentSlug"), createdAt = 0, updatedAt = 0,
                )
            }
        }

        const val HEVY = """title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe
Push,"28 Mar 2025, 17:29","28 Mar 2025, 18:34","Felt strong, slept well",Bench Press (Barbell),,,0,warmup,40,10,,,
Push,"28 Mar 2025, 17:29","28 Mar 2025, 18:34","Felt strong, slept well",Bench Press (Barbell),,,1,normal,82.5,5,,,8.5
Push,"28 Mar 2025, 17:29","28 Mar 2025, 18:34","Felt strong, slept well",Bench Press (Barbell),,,2,dropset,60,8,,,
Run,"30 Mar 2025, 08:00","30 Mar 2025, 08:25",,Treadmill,,,0,normal,,,5,1500,
"""

        const val STRONG_OLD = """Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE
2024-03-04 18:05:32,"Push Day",1h 5m,"Bench Press (Barbell)",W,95,10,0,0,"","Felt strong",
2024-03-04 18:05:32,"Push Day",1h 5m,"Bench Press (Barbell)",1,135,8,0,0,"Pause","Felt strong",8
2024-03-04 18:05:32,"Push Day",1h 5m,"Bench Press (Barbell)",Rest Timer,0,0,0,90,"","Felt strong",
2024-03-04 18:05:32,"Push Day",1h 5m,"Bench Press (Barbell)",F,135,7,0,0,"","Felt strong",9
2024-03-06 07:30:00,"Pull Day",48m,"Pull Up (Assisted)",1,-40,8,0,0,"","",
2024-03-06 07:30:00,"Pull Day",48m,"Running",1,0,0,3.1,1500,"","",
"""

        const val STRONG_NEW = """Workout #;Date;Workout Name;Duration (sec);Exercise Name;Set Order;Weight (kg);Reps;RPE;Distance (meters);Seconds;Notes;Workout Notes
7;2026-05-10 07:30:00;Legs;2700;Squat (Barbell);1;82,5;5;;;0;;
7;2026-05-10 07:30:00;Legs;2700;Sled Push;1;100;0;;400;60;;
"""
    }
}
