package com.konradmalinowski.gymtracker.data.transfer

import com.konradmalinowski.gymtracker.domain.tr
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

const val BACKUP_FORMAT = "gymtracker.backup"
const val BACKUP_VERSION = 2

class InvalidBackupException(message: String) : Exception(message)

data class ExerciseRef(val slug: String?, val name: String?)

data class Bundle(
    val tables: Map<String, List<Row>>,
    val settings: Map<String, String> = emptyMap(),
    /** How to find a catalog exercise that has another id on this phone. */
    val exerciseRefs: Map<String, ExerciseRef> = emptyMap(),
    val exportedAt: Long? = null,
)

fun decodeBackup(text: String): Bundle {
    val root = runCatching { Json.parseToJsonElement(text.removePrefix("\uFEFF")) as JsonObject }
        .getOrElse { throw InvalidBackupException(tr("This file is not a GymTracker backup.", "To nie jest kopia zapasowa GymTrackera.")) }
    val format = (root["format"] as? JsonPrimitive)?.contentOrNull
    if (format == PlanFile.FORMAT) {
        throw InvalidBackupException(tr("This file holds a single plan. Open it in Training: menu in the top corner, Import a plan from a file.", "W tym pliku jest sam plan. Wczytaj go w zakładce Trening: menu w górnym rogu, Wczytaj plan z pliku."))
    }
    if (format != BACKUP_FORMAT) {
        throw InvalidBackupException(tr("This file is not a GymTracker backup.", "To nie jest kopia zapasowa GymTrackera."))
    }
    val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: throw InvalidBackupException(tr("The backup has no version number.", "Kopia nie ma numeru wersji."))
    if (version > BACKUP_VERSION) throw InvalidBackupException(tr("This backup was made by a newer version of GymTracker. Update the app first.", "Ta kopia pochodzi z nowszej wersji GymTrackera. Najpierw zaktualizuj aplikację."))
    val data = root["data"] as? JsonObject ?: throw InvalidBackupException(tr("The backup has no data section.", "W kopii brakuje danych."))

    fun list(source: JsonObject, key: String) = (source[key] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    fun JsonObject.id() = text("id") ?: throw InvalidBackupException(tr("A record in the backup has no id.", "Jeden z wpisów w kopii nie ma identyfikatora."))

    val plans = list(data, "plans")
    val days = plans.flatMap { plan -> list(plan, "days").map { it to plan.id() } }
    val sessions = list(data, "sessions")
    val entries = sessions.flatMap { session -> list(session, "exercises").map { it to session.id() } }
    val custom = list(data, "customExercises")

    val refs = mutableMapOf<String, ExerciseRef>()
    entries.forEach { (entry, _) -> entry.text("exerciseId")?.let { refs[it] = ExerciseRef(null, entry.text("exerciseNameSnapshot")) } }
    list(data, "exerciseRefs").forEach { ref -> refs[ref.id()] = ExerciseRef(ref.text("catalogSlug"), ref.text("nameEn")) }

    return Bundle(
        tables = mapOf(
            "user_profile" to listOfNotNull((data["profile"] as? JsonObject)?.toRow(mapOf("id" to "local"))),
            "exercise" to custom.map { it.toRow(mapOf("source" to "custom", "catalog_slug" to null), setOf("muscles")) },
            "exercise_muscle" to custom.flatMap { exercise ->
                list(exercise, "muscles").map {
                    mapOf("exercise_id" to exercise.id(), "muscle_slug" to (it.text("slug") ?: it.text("muscleSlug")), "role" to it.text("role"))
                }
            },
            "exercise_user_data" to list(data, "exerciseUserData").map { it.toRow() },
            "exercise_video" to list(data, "exerciseVideos").map { it.toRow(mapOf("source" to "user")) },
            "plan" to plans.map { it.toRow(skip = setOf("days")) },
            "plan_day" to days.map { (day, planId) -> day.toRow(mapOf("plan_id" to planId), setOf("exercises")) },
            "plan_day_exercise" to days.flatMap { (day, _) -> list(day, "exercises").map { it.toRow(mapOf("plan_day_id" to day.id())) } },
            "workout_session" to sessions.map { it.toRow(skip = setOf("exercises")) },
            "session_exercise" to entries.map { (entry, sessionId) -> entry.toRow(mapOf("session_id" to sessionId), setOf("sets")) },
            "workout_set" to entries.flatMap { (entry, sessionId) ->
                list(entry, "sets").map {
                    it.toRow(mapOf("session_exercise_id" to entry.id(), "session_id" to sessionId, "exercise_id" to entry.text("exerciseId")))
                }.sortedBy { it["parent_set_id"] != null }
            },
            "body_metric_entry" to list(data, "bodyMetrics").map { it.toRow() },
            "progress_photo" to list(data, "progressPhotos").map { it.toRow() },
            "target" to list(data, "targets").map { it.toRow() },
            "daily_goal" to list(data, "dailyGoals").map { it.toRow() },
            "daily_goal_entry" to list(data, "dailyGoalEntries").map { it.toRow() },
            "daily_reminder" to list(data, "dailyReminders").map { it.toRow() },
            "daily_reminder_response" to list(data, "dailyReminderResponses").map { it.toRow() },
        ),
        settings = list(data, "settings").mapNotNull { row -> row.text("key")?.let { it to (row["value"] ?: JsonNull).toString() } }.toMap(),
        exerciseRefs = refs,
        exportedAt = (root["exportedAt"] as? JsonPrimitive)?.longOrNull,
    )
}

fun encodeBackup(bundle: Bundle, appVersion: String, now: Long): String {
    fun rows(table: String) = bundle.tables[table].orEmpty()
    fun plain(table: String) = JsonArray(rows(table).map { it.toJson() })
    val muscles = rows("exercise_muscle").groupBy { it["exercise_id"] }
    val days = rows("plan_day").groupBy { it["plan_id"] }
    val dayExercises = rows("plan_day_exercise").groupBy { it["plan_day_id"] }
    val entries = rows("session_exercise").groupBy { it["session_id"] }
    val sets = rows("workout_set").groupBy { it["session_exercise_id"] }

    val data = buildMap<String, JsonElement> {
        put("profile", rows("user_profile").firstOrNull()?.toJson() ?: JsonNull)
        put(
            "settings",
            JsonArray(
                bundle.settings.map { (key, value) ->
                    JsonObject(mapOf("key" to JsonPrimitive(key), "value" to Json.parseToJsonElement(value), "updatedAt" to JsonPrimitive(now)))
                },
            ),
        )
        put(
            "customExercises",
            JsonArray(
                rows("exercise").map { exercise ->
                    val refs = muscles[exercise["id"]].orEmpty().map {
                        JsonObject(mapOf("slug" to JsonPrimitive(it["muscle_slug"] as String), "role" to JsonPrimitive(it["role"] as String)))
                    }
                    exercise.toJson(mapOf("muscles" to JsonArray(refs)))
                },
            ),
        )
        put("exerciseUserData", plain("exercise_user_data"))
        put("exerciseVideos", plain("exercise_video"))
        put(
            "exerciseRefs",
            JsonArray(
                bundle.exerciseRefs.map { (id, ref) ->
                    JsonObject(mapOf("id" to JsonPrimitive(id), "catalogSlug" to JsonPrimitive(ref.slug), "nameEn" to JsonPrimitive(ref.name)))
                },
            ),
        )
        put(
            "plans",
            JsonArray(
                rows("plan").map { plan ->
                    val nested = days[plan["id"]].orEmpty().map { day ->
                        day.toJson(mapOf("exercises" to JsonArray(dayExercises[day["id"]].orEmpty().map { it.toJson() })))
                    }
                    plan.toJson(mapOf("days" to JsonArray(nested)))
                },
            ),
        )
        put(
            "sessions",
            JsonArray(
                rows("workout_session").map { session ->
                    val nested = entries[session["id"]].orEmpty().map { entry ->
                        entry.toJson(mapOf("sets" to JsonArray(sets[entry["id"]].orEmpty().map { it.toJson() })))
                    }
                    session.toJson(mapOf("exercises" to JsonArray(nested)))
                },
            ),
        )
        put("personalRecords", JsonArray(emptyList()))
        put("bodyMetrics", plain("body_metric_entry"))
        put("progressPhotos", plain("progress_photo"))
        put("targets", plain("target"))
        put("dailyGoals", plain("daily_goal"))
        put("dailyGoalEntries", plain("daily_goal_entry"))
        put("dailyReminders", plain("daily_reminder"))
        put("dailyReminderResponses", plain("daily_reminder_response"))
    }
    fun obj(vararg pairs: Pair<String, JsonElement>) = JsonObject(mapOf(*pairs))
    return obj(
        "format" to JsonPrimitive(BACKUP_FORMAT),
        "version" to JsonPrimitive(BACKUP_VERSION),
        "exportedAt" to JsonPrimitive(now),
        "app" to obj("version" to JsonPrimitive(appVersion), "schemaVersion" to JsonPrimitive(3)),
        "units" to obj("weight" to JsonPrimitive("kg"), "length" to JsonPrimitive("cm")),
        "counts" to obj(
            "sessions" to JsonPrimitive(rows("workout_session").size),
            "sets" to JsonPrimitive(rows("workout_set").size),
            "exercises" to JsonPrimitive(rows("exercise").size),
        ),
        "data" to JsonObject(data),
    ).toString()
}

/** Deleted rows, discarded workouts and everything inside them. A backup carries them, but a preview that counts them looks wrong. */
fun hiddenIds(tables: Map<String, List<Row>>): Set<Any?> {
    val hidden = mutableSetOf<Any?>()
    // TABLES lists parents before their children.
    for (spec in TABLES) for (row in tables[spec.name].orEmpty()) {
        val parents = listOfNotNull(row["session_id"], row["session_exercise_id"], row["plan_id"].takeIf { spec.name == "plan_day" }, row["plan_day_id"].takeIf { spec.name == "plan_day_exercise" })
        if (row["deleted_at"] != null || row["status"] == "discarded" || parents.any { it in hidden }) hidden += row["id"]
    }
    return hidden - null
}
