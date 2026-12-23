package com.konradmalinowski.gymtracker.domain

enum class OneRmFormula(val key: String, val label: String) {
    EPLEY("epley", "Epley"),
    BRZYCKI("brzycki", "Brzycki");

    fun estimate(weightKg: Double, reps: Int): Double = when {
        reps == 1 -> weightKg
        this == EPLEY -> weightKg * (1 + reps / 30.0)
        else -> weightKg * 36 / (37 - reps)
    }

    fun weightFor(oneRmKg: Double, reps: Int): Double = when {
        reps == 1 -> oneRmKg
        this == EPLEY -> oneRmKg / (1 + reps / 30.0)
        else -> oneRmKg * (37 - reps) / 36
    }

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: EPLEY
    }
}

/** Both formulas drift badly past this rep count, so longer sets give no estimate. */
const val MAX_ESTIMATE_REPS = 12

fun estimateOneRm(type: SetType, weightKg: Double?, reps: Int?, formula: OneRmFormula): Double? {
    if (!type.records || weightKg == null || reps == null) return null
    if (weightKg <= 0 || reps !in 1..MAX_ESTIMATE_REPS) return null
    return formula.estimate(weightKg, reps)
}
