package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.domain.TrackingType
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {
    private val assets = File("src/main/assets")
    private val rows = Json.parseToJsonElement(File(assets, "exercises.catalog.json").readText()).jsonObject.getValue("exercises").jsonArray.map { it.jsonObject }
    private fun column(name: String) = rows.map { it.getValue(name).jsonPrimitive.content }

    @Test
    fun everyExerciseCanBeToldApart() {
        assertEquals(2791, rows.size)
        for (name in listOf("catalogSlug", "nameEn", "namePl")) {
            val values = column(name).map { it.lowercase() }
            assertEquals(name, emptyList<String>(), values.groupBy { it }.filterValues { it.size > 1 }.keys.toList())
            assertTrue(name, values.none { it.isBlank() || it == "null" })
        }
    }

    @Test
    fun everyExerciseIsUsableInTheApp() {
        assertEquals(emptySet<String>(), column("trackingType").toSet() - TrackingType.entries.map { it.key }.toSet())
        assertTrue(rows.all { it.getValue("primaryMuscles").jsonArray.isNotEmpty() })
        val missing = rows.flatMap { it.getValue("images").jsonArray }.map { it.jsonPrimitive.content }.filterNot { File(assets, it).exists() || File(assets, "exercises/$it").exists() }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun polishNotesBelongToExercises() {
        val notes = Json.parseToJsonElement(File(assets, "exercises.notes.pl.json").readText()).jsonObject.keys
        assertEquals(emptySet<String>(), notes - column("catalogSlug").toSet())
    }
}
