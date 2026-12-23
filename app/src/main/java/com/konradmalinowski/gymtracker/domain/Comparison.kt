package com.konradmalinowski.gymtracker.domain

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

private fun signed(value: Double, text: String) = if (value > 0) "+$text" else "−$text"

/** What changed since the same set last time, or null when nothing did. Lists every value that moved, so a heavier set with fewer reps shows both. */
fun setDelta(now: SetValues, before: SetValues, tracking: TrackingType, unit: WeightUnit): String? {
    val weight = unit.display(now.weightKg ?: 0.0) - unit.display(before.weightKg ?: 0.0)
    val reps = (now.reps ?: 0) - (before.reps ?: 0)
    val seconds = (now.durationSeconds ?: 0) - (before.durationSeconds ?: 0)
    val metres = (now.distanceM ?: 0.0) - (before.distanceM ?: 0.0)
    return listOfNotNull(
        if (tracking.hasDistance && abs(metres) >= 1) signed(metres, formatDistance(abs(metres))) else null,
        if (tracking.hasWeight && weight != 0.0) signed(weight, "${trimNumber(abs(weight))} ${unit.label}") else null,
        if (tracking.hasReps && reps != 0) signed(reps.toDouble(), tr(count(abs(reps), Noun.REP), "${abs(reps)} powt.")) else null,
        if (tracking.hasDuration && seconds != 0) signed(seconds.toDouble(), formatClock(abs(seconds))) else null,
    ).joinToString(", ").ifEmpty { null }
}

/** Up or down in percent, or null when there is nothing to compare with. */
fun percentChange(now: Double, before: Double): Int? = if (before <= 0) null else Math.round((now - before) / before * 100).toInt()

fun signedPercent(change: Int) = when {
    change > 0 -> "+$change%"
    change < 0 -> "\u2212${-change}%"
    else -> tr("no change", "bez zmian")
}

/** Round values for a chart's horizontal lines, at most three, the last one at or above [max]. [whole] keeps them countable. */
fun axisSteps(max: Double, whole: Boolean = false): List<Double> {
    if (max <= 0) return emptyList()
    val raw = max / 3
    val power = 10.0.pow(floor(log10(raw)))
    var step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * power }.first { it >= raw * (1 - 1e-9) }
    if (whole) step = ceil(step)
    return List(ceil(max / step - 1e-9).toInt()) { step * (it + 1) }
}

/** A set as the turn order sees it. */
data class SetTurn(val id: String, val entryId: String, val isDrop: Boolean, val completedAt: Long?)

/**
 * The set to log next: a drop straight after its parent, then the superset partner in [upNext], then the rest of the exercise
 * trained last, then the first open set after it, then whatever is still open.
 */
fun nextSet(sets: List<SetTurn>, upNext: String?): String? {
    val lastAt = sets.indices.filter { sets[it].completedAt != null }.maxByOrNull { sets[it].completedAt!! }
    val open = sets.filter { it.completedAt == null }
    if (lastAt == null) return open.firstOrNull()?.id
    sets.getOrNull(lastAt + 1)?.let { if (it.isDrop && it.completedAt == null) return it.id }
    upNext?.let { entry -> open.firstOrNull { it.entryId == entry }?.let { return it.id } }
    return (
        open.firstOrNull { it.entryId == sets[lastAt].entryId }
            ?: sets.drop(lastAt + 1).firstOrNull { it.completedAt == null }
            ?: open.firstOrNull()
        )?.id
}
