package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.data.settings.Settings
import com.konradmalinowski.gymtracker.data.settings.reminderDaysJson
import com.konradmalinowski.gymtracker.data.settings.settingsFrom
import com.konradmalinowski.gymtracker.data.transfer.*
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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
    fun `a shared plan is named as one`() {
        val error = assertThrows(InvalidBackupException::class.java) { decodeBackup(encodePlan(PlanFile(name = "PPL"))) }
        assertTrue(error.message, "plan" in error.message!!)
    }

    @Test
    fun `csv saved again by a spreadsheet still has its dates`() {
        val row = groupCsv("date;time;exercise;weight_kg\n31.01.2026;9:05;Squat;82,5\n").single().rows.single()
        assertEquals("2026-01-31" to "09:05", row["date"] to row["time"])
        assertEquals("2026-02-03", groupCsv("date,exercise\n3.2.2026 00:00,Squat\n").single().rows.single()["date"])
        assertEquals("2026-01-31", groupCsv("date,exercise\n2026-01-31,Squat\n").single().rows.single()["date"])
    }

    @Test
    fun `text is read in the encoding it was saved in`() {
        val text = "zażółć,gęślą"
        val mark = "\uFEFF$text"
        listOf(text.toByteArray(), mark.toByteArray(), mark.toByteArray(Charsets.UTF_16LE), mark.toByteArray(Charsets.UTF_16BE), text.toByteArray(charset("windows-1250")))
            .forEach { assertEquals(text, decodeText(it)) }
        assertEquals("", decodeText(byteArrayOf()))
    }

    @Test
    fun `archives repacked with a folder on top are read`() {
        val staging = Files.createTempDirectory("staging").toFile()
        fun read(vararg files: Pair<String, String>): String? {
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { zip -> files.forEach { (name, text) -> zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()) } }
            return readArchive(out.toByteArray().inputStream(), staging)
        }
        try {
            assertEquals("{}", read("copy/other.json" to "x", "__MACOSX/copy/._backup.json" to "junk", "copy/backup.json" to "{}", "copy/photos/a.jpg" to "img", "copy/photos/../../evil.jpg" to "img"))
            assertEquals(listOf("a.jpg"), staging.walk().filter { it.isFile }.map { it.name }.toList())
            assertEquals("{}", read("gymtracker-2026-12-24.json" to "{}", "notes.txt" to "x"))
            assertEquals("a,b", read("strong.csv" to "a,b"))
            assertNull(read("notes.txt" to "x"))
            assertThrows(InvalidBackupException::class.java) { read("[Content_Types].xml" to "", "xl/workbook.xml" to "") }
        } finally {
            staging.deleteRecursively()
        }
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
