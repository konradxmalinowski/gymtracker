package com.konradmalinowski.gymtracker.domain

import kotlin.math.max
import kotlin.math.roundToInt

enum class Advice { FIRST_TIME, INCREASE_WEIGHT, ADD_REP, REPEAT }

data class Suggestion(val advice: Advice, val weightKg: Double? = null, val reps: Int? = null)

data class ProgressionInput(
    val lastSets: List<SetValues>,
    val targetMin: Int?,
    val targetMax: Int?,
    val isLowerBody: Boolean,
    val isDumbbell: Boolean,
    val upperIncrementKg: Double,
    val lowerIncrementKg: Double,
)

/** Double progression: fill the rep range first, then add weight and start the range again. */
fun suggestNext(input: ProgressionInput): Suggestion {
    val sets = input.lastSets.filter { it.weightKg != null && it.reps != null }
    if (sets.isEmpty()) return Suggestion(Advice.FIRST_TIME)
    val fewestReps = sets.minOf { it.reps!! }
    val min = input.targetMin ?: input.targetMax ?: max(1, fewestReps - 2)
    val top = input.targetMax ?: input.targetMin ?: (fewestReps + 2)
    val weight = sets.last().weightKg!!
    return when {
        fewestReps >= top -> {
            val raised = weight + if (input.isLowerBody) input.lowerIncrementKg else input.upperIncrementKg
            val next = if (input.isDumbbell) max((raised / 2).roundToInt() * 2.0, weight + 2) else raised
            Suggestion(Advice.INCREASE_WEIGHT, next, min)
        }
        fewestReps < min -> Suggestion(Advice.REPEAT, weight, min)
        else -> Suggestion(Advice.ADD_REP, weight, fewestReps + 1)
    }
}
