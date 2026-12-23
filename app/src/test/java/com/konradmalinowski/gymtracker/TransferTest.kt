package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.data.settings.Settings
import com.konradmalinowski.gymtracker.data.settings.reminderDaysJson
import com.konradmalinowski.gymtracker.data.settings.settingsFrom
import com.konradmalinowski.gymtracker.data.transfer.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TransferTest {
    @Test
    fun `csv survives commas quotes line breaks and formulas`() {
        val rows = listOf(listOf("a,b", "say \"hi\"", "two\nlines"), listOf("=SUM(A1)", "", "zażółć"))
        val decoded = decodeCsv(encodeCsv(rows))
        assertEquals(rows[0], decoded[0])
        assertEquals(listOf("'=SUM(A1)", "", "zażółć"), decoded[1])
    }

    @Test
    fun `csv rows group into workouts`() {
        val groups = groupCsv("Date,Exercise,session_title,weight_kg\n2026-01-02,Squat,Legs,100\n2026-01-02,Lunge,Legs,40\n2026-01-03,'-Curl,Arms,12\n,Nothing,,\n")
        assertEquals(listOf(2, 1), groups.map { it.rows.size })
        assertEquals("-Curl", groups[1].rows[0]["exercise"])
        assertThrows(InvalidBackupException::class.java) { groupCsv("foo,bar\n1,2") }
    }

    @Test
    fun `backup round trips nested rows`() {
        val tables = mapOf(
            "plan" to listOf(mapOf("id" to "p", "name" to "PPL", "is_active" to 1L)),
            "plan_day" to listOf(mapOf("id" to "d", "plan_id" to "p", "name" to "Push")),
            "plan_day_exercise" to listOf(mapOf("id" to "pe", "plan_day_id" to "d", "exercise_id" to "x", "target_sets" to 3L)),
            "workout_session" to listOf(mapOf("id" to "s", "title" to "Push", "status" to "completed", "paused_ms" to 0L)),
            "session_exercise" to listOf(mapOf("id" to "e", "session_id" to "s", "exercise_id" to "x", "exercise_name_snapshot" to "Bench")),
            "workout_set" to listOf(
                mapOf("id" to "1", "session_exercise_id" to "e", "session_id" to "s", "exercise_id" to "x", "weight_kg" to 82.5, "is_completed" to 1L, "parent_set_id" to null),
                mapOf("id" to "2", "session_exercise_id" to "e", "session_id" to "s", "exercise_id" to "x", "weight_kg" to 60.0, "is_completed" to 1L, "parent_set_id" to "1"),
            ),
        )
        val restored = decodeBackup(encodeBackup(Bundle(tables, mapOf("appearance.theme" to "\"dark\"")), "2.0.0", 5))
        for ((name, rows) in tables) assertEquals(name, rows, restored.tables[name])
        assertEquals("\"dark\"", restored.settings["appearance.theme"])
    }

    @Test
    fun `foreign and newer files are refused`() {
        listOf("", "[]", "{\"format\":\"other\"}", "{\"format\":\"gymtracker.backup\",\"version\":99,\"data\":{}}")
            .forEach { text -> assertThrows(text, InvalidBackupException::class.java) { decodeBackup(text) } }
    }

    @Test
    fun `broken settings fall back to defaults`() {
        assertEquals(Settings(), settingsFrom(emptyMap()))
        assertEquals(Settings(), settingsFrom(mapOf("appearance.theme" to "{", "units.weight" to "7")))
    }

    @Test
    fun `reminder days convert to the old Sunday-based list`() {
        assertEquals("[0,1]", reminderDaysJson(0b1000001))
    }
}
