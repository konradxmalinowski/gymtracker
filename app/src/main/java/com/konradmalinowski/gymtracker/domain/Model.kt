package com.konradmalinowski.gymtracker.domain

/** Set types and what each one counts towards. Database keys must stay stable: they are shared with old backups. */
enum class SetType(val key: String, private val en: String, private val pl: String, val volume: Boolean, val records: Boolean, val counted: Boolean) {
    NORMAL("normal", "Working", "Robocza", true, true, true),
    WARMUP("warmup", "Warm-up", "Rozgrzewka", false, false, false),
    DROP("drop", "Drop", "Drop set", true, false, false),
    FAILURE("failure", "To failure", "Do upadku", true, true, true),
    ASSISTED("assisted", "Assisted", "Z asekuracją", false, false, true),
    PARTIAL("partial", "Partial reps", "Częściowe", false, false, true);

    val label get() = tr(en, pl)

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

enum class TrackingType(val key: String, private val en: String, private val pl: String) {
    WEIGHT_REPS("weight_reps", "Weight and reps", "Ciężar i powtórzenia"),
    BODYWEIGHT_REPS("bodyweight_reps", "Body weight and reps", "Ciężar ciała i powtórzenia"),
    REPS_ONLY("reps_only", "Reps only", "Same powtórzenia"),
    DURATION("duration", "Time", "Czas"),
    DISTANCE_DURATION("distance_duration", "Distance and time", "Dystans i czas"),
    WEIGHTED_DURATION("weighted_duration", "Weight and time", "Ciężar i czas");

    val label get() = tr(en, pl)
    val hasWeight get() = this == WEIGHT_REPS || this == WEIGHTED_DURATION || this == BODYWEIGHT_REPS

    /** The weight is what gets added to the body, so an empty field is a complete answer. */
    val isBodyweight get() = this == BODYWEIGHT_REPS
    val hasReps get() = this == WEIGHT_REPS || this == REPS_ONLY || this == BODYWEIGHT_REPS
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
