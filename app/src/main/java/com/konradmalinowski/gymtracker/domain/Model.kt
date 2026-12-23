package com.konradmalinowski.gymtracker.domain

/** Set types and what each one counts towards. Database keys must stay stable: they are shared with old backups. */
enum class SetType(val key: String, val label: String, val volume: Boolean, val records: Boolean, val counted: Boolean) {
    NORMAL("normal", "Working", true, true, true),
    WARMUP("warmup", "Warm-up", false, false, false),
    DROP("drop", "Drop", true, false, false),
    FAILURE("failure", "To failure", true, true, true),
    ASSISTED("assisted", "Assisted", false, false, true),
    PARTIAL("partial", "Partial reps", false, false, true);

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

enum class TrackingType(val key: String, val label: String) {
    WEIGHT_REPS("weight_reps", "Weight and reps"),
    REPS_ONLY("reps_only", "Reps only"),
    DURATION("duration", "Time"),
    DISTANCE_DURATION("distance_duration", "Distance and time"),
    WEIGHTED_DURATION("weighted_duration", "Weight and time");

    val hasWeight get() = this == WEIGHT_REPS || this == WEIGHTED_DURATION
    val hasReps get() = this == WEIGHT_REPS || this == REPS_ONLY
    val hasDuration get() = this == DURATION || this == DISTANCE_DURATION || this == WEIGHTED_DURATION
    val hasDistance get() = this == DISTANCE_DURATION

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: WEIGHT_REPS
    }
}

data class SetValues(
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val distanceM: Double? = null,
    val rpe: Double? = null,
)

fun volumeOf(type: SetType, weightKg: Double?, reps: Int?): Double =
    if (type.volume && weightKg != null && reps != null) weightKg * reps else 0.0
