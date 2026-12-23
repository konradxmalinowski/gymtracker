package com.konradmalinowski.gymtracker.data.transfer

import com.konradmalinowski.gymtracker.domain.tr
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A plan as a file for someone else: no ids and no history, exercises are found again by slug or name. */
@Serializable
data class PlanFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val name: String,
    val description: String? = null,
    val days: List<PlanFileDay> = emptyList(),
) {
    companion object {
        const val FORMAT = "gymtracker.plan"
        const val VERSION = 1
    }
}

@Serializable
data class PlanFileDay(val name: String, val note: String? = null, val weekdays: Int = 0, val exercises: List<PlanFileExercise> = emptyList())

@Serializable
data class PlanFileExercise(
    val slug: String? = null,
    val name: String,
    val sets: Int? = null,
    val repMin: Int? = null,
    val repMax: Int? = null,
    val rpe: Double? = null,
    val restSeconds: Int? = null,
    val superset: Int? = null,
    val note: String? = null,
    /** Only for exercises that are not in the catalog, so the other phone can create them. */
    val custom: PlanFileCustom? = null,
)

@Serializable
data class PlanFileCustom(
    val trackingType: String = "weight_reps",
    val equipment: String? = null,
    val primaryMuscles: List<String> = emptyList(),
    val secondaryMuscles: List<String> = emptyList(),
    val instructions: String = "[]",
)

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

fun encodePlan(plan: PlanFile): String = json.encodeToString(PlanFile.serializer(), plan)

fun decodePlan(text: String): PlanFile {
    val plan = runCatching { json.decodeFromString(PlanFile.serializer(), text.removePrefix("\uFEFF")) }.getOrNull()
    if (plan == null || plan.format != PlanFile.FORMAT) throw InvalidBackupException(tr("This file is not a GymTracker plan.", "To nie jest plan z GymTrackera."))
    if (plan.version > PlanFile.VERSION) throw InvalidBackupException(tr("This plan was made by a newer version of GymTracker. Update the app first.", "Ten plan pochodzi z nowszej wersji GymTrackera. Najpierw zaktualizuj aplikację."))
    fun Int?.within(range: IntRange) = this?.coerceIn(range)
    return plan.copy(
        days = plan.days.map { day ->
            day.copy(
                weekdays = day.weekdays and 0b1111111,
                exercises = day.exercises.map {
                    it.copy(sets = it.sets.within(1..20), repMin = it.repMin.within(1..999), repMax = it.repMax.within(1..999), rpe = it.rpe?.coerceIn(1.0, 10.0), restSeconds = it.restSeconds.within(0..3600))
                },
            )
        },
    )
}
