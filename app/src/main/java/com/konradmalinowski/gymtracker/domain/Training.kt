package com.konradmalinowski.gymtracker.domain

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToLong

private const val DELOAD_WEIGHT = .9
private const val DELOAD_SETS = .6
const val DELOAD_DAYS = 7L

fun deloadSets(planned: Int) = max(1, ceil(planned * DELOAD_SETS).toInt())
fun deloadWeight(kg: Double, unit: WeightUnit) = unit.roundToStep(kg * DELOAD_WEIGHT)
fun isDeload(until: LocalDate?, date: LocalDate) = until != null && date <= until && date > until.minusDays(DELOAD_DAYS)

/** The nearest weight that can be loaded in steps of the unit on screen. */
fun WeightUnit.roundToStep(kg: Double) = toKg((fromKg(kg) / step).roundToLong() * step)

private val WARMUP_STEPS = listOf(.4 to 10, .6 to 6, .8 to 3)

/** Climbs to the working weight. A step that would repeat the one before it, or reach the working weight, is left out. */
fun warmupSets(workingKg: Double, barKg: Double, unit: WeightUnit): List<SetValues> = buildList {
    WARMUP_STEPS.forEach { (share, reps) ->
        val kg = max(unit.roundToStep(workingKg * share), barKg)
        if (kg > 0 && kg < workingKg - .01 && kg > (lastOrNull()?.weightKg ?: 0.0) + .01) add(SetValues(kg, reps))
    }
}

/** One member of a superset, in workout order. */
data class SupersetMember(val id: String, val group: Int?, val done: Int, val open: Int, val lastDoneAt: Long?)

/** The exercise to walk over to after the set ticked last, or null when that set was not part of an unfinished superset. */
fun nextInSuperset(members: List<SupersetMember>): String? {
    val latest = members.filter { it.lastDoneAt != null }.maxByOrNull { it.lastDoneAt!! } ?: return null
    val round = members.filter { it.group != null && it.group == latest.group }
    val at = round.indexOf(latest)
    if (at < 0) return null
    val inTurn = round.drop(at + 1) + round.take(at + 1)
    return inTurn.filter { it.open > 0 }.minByOrNull { it.done }?.id?.takeIf { it != latest.id || round.size == 1 }
}

private const val PLATEAU_WINDOW = 3

/**
 * True when none of the last three sessions beat what came before them. [best] holds the top value of each session, oldest first.
 * The first session of an exercise is a baseline, so at least four are needed.
 */
fun isPlateau(best: List<Double>): Boolean {
    if (best.size <= PLATEAU_WINDOW) return false
    return best.takeLast(PLATEAU_WINDOW).max() <= best.dropLast(PLATEAU_WINDOW).max() + 1e-6
}

const val DEFAULT_MUSCLE_TARGET = 10

/** A set counts fully for the muscle it is meant for and half for the ones that help. */
fun muscleShare(role: String) = if (role == "primary") 1.0 else .5
