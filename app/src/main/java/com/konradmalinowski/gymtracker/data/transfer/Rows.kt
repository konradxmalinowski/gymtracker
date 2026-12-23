package com.konradmalinowski.gymtracker.data.transfer

import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import com.konradmalinowski.gymtracker.domain.tr
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** A database row by column name. Backups and the old database share column names, so both read into this. */
typealias Row = Map<String, Any?>

data class TableSpec(
    val name: String,
    private val title: Pair<String, String>?,
    val keys: List<String> = listOf("id"),
    val stamp: String = "updated_at",
) {
    val label get() = title?.let { (en, pl) -> tr(en, pl) }
}

/** Parents come before children, so inserting in this order never breaks a foreign key. */
val TABLES = listOf(
    TableSpec("user_profile", "Profile" to "Profil"),
    TableSpec("exercise", "Custom exercises" to "Własne ćwiczenia"),
    TableSpec("exercise_user_data", "Exercise notes and favourites" to "Notatki i ulubione ćwiczenia", listOf("exercise_id")),
    TableSpec("exercise_muscle", null, listOf("exercise_id", "muscle_slug", "role")),
    TableSpec("exercise_video", "Exercise videos" to "Filmy do ćwiczeń"),
    TableSpec("plan", "Plans" to "Plany"),
    TableSpec("plan_day", null),
    TableSpec("plan_day_exercise", null),
    TableSpec("workout_session", "Workouts" to "Treningi"),
    TableSpec("session_exercise", null),
    TableSpec("workout_set", "Sets" to "Serie"),
    TableSpec("body_metric_entry", "Measurements" to "Pomiary"),
    TableSpec("progress_photo", "Photos" to "Zdjęcia"),
    TableSpec("target", "Targets" to "Cele siłowe i pomiarowe"),
    TableSpec("daily_goal", "Goals" to "Cele dzienne"),
    TableSpec("daily_goal_entry", null, listOf("goal_id", "local_date")),
    TableSpec("daily_reminder", "Reminders" to "Przypomnienia"),
    TableSpec("daily_reminder_response", null, listOf("reminder_id", "local_date"), "responded_at"),
)

private val BOOLEAN_COLUMNS = setOf("is_favorite", "is_active", "is_completed", "is_enabled", "is_current", "is_deload")
private val JSON_COLUMNS = setOf("aliases", "instructions", "images")

fun String.toSnake() = replace(Regex("[A-Z]")) { "_" + it.value.lowercase() }
fun String.toCamel() = replace(Regex("_([a-z])")) { it.groupValues[1].uppercase() }

fun Cursor.rows(): List<Row> = use { cursor ->
    buildList {
        while (cursor.moveToNext()) {
            add(
                (0 until cursor.columnCount).associate { i ->
                    cursor.getColumnName(i) to when (cursor.getType(i)) {
                        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i)
                        Cursor.FIELD_TYPE_STRING -> cursor.getString(i)
                        else -> null
                    }
                },
            )
        }
    }
}

fun SupportSQLiteDatabase.columnsOf(table: String): Set<String> =
    query("PRAGMA table_info(`$table`)").rows().mapTo(mutableSetOf()) { it["name"] as String }

fun Row.toJson(nested: Map<String, JsonElement> = emptyMap()) = JsonObject(
    entries.associate { (column, value) ->
        column.toCamel() to when {
            value == null -> JsonNull
            column in BOOLEAN_COLUMNS -> JsonPrimitive(value == 1L)
            column in JSON_COLUMNS -> runCatching { Json.parseToJsonElement(value as String) }.getOrDefault(JsonArray(emptyList()))
            value is Number -> JsonPrimitive(value)
            else -> JsonPrimitive(value as String)
        }
    } + nested,
)

fun JsonObject.toRow(extra: Row = emptyMap(), skip: Set<String> = emptySet()): Row =
    entries.filter { it.key !in skip }.associate { (key, value) -> key.toSnake() to value.toColumn() } + extra

private fun JsonElement.toColumn(): Any? = when (this) {
    is JsonNull -> null
    is JsonPrimitive -> if (isString) content else booleanOrNull?.let { if (it) 1L else 0L } ?: longOrNull ?: doubleOrNull
    else -> toString()
}
