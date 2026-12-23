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
    val isBodyweight: Boolean = false,
)

/** Double progression: fill the rep range first, then add weight and start the range again. */
fun suggestNext(input: ProgressionInput): Suggestion {
    if (input.isBodyweight) return suggestBodyweight(input)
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

/** Without a rep goal there is no point at which extra load is due, so reps simply grow. */
private fun suggestBodyweight(input: ProgressionInput): Suggestion {
    val sets = input.lastSets.filter { it.reps != null }
    if (sets.isEmpty()) return Suggestion(Advice.FIRST_TIME)
    val fewestReps = sets.minOf { it.reps!! }
    val added = sets.last().weightKg?.takeIf { it > 0 }
    val top = input.targetMax ?: input.targetMin
    return when {
        top != null && fewestReps >= top -> Suggestion(Advice.INCREASE_WEIGHT, (added ?: 0.0) + input.upperIncrementKg, input.targetMin ?: top)
        input.targetMin != null && fewestReps < input.targetMin -> Suggestion(Advice.REPEAT, added, input.targetMin)
        else -> Suggestion(Advice.ADD_REP, added, fewestReps + 1)
    }
}
