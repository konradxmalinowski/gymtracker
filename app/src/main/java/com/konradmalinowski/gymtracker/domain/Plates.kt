package com.konradmalinowski.gymtracker.domain

data class PlateLoad(val perSide: List<Pair<Double, Int>>, val achievedKg: Double, val deltaKg: Double)

/** Greedy fill for one side of the bar, largest plate first. Null when the target is lighter than the bar. */
fun loadPlates(targetKg: Double, barKg: Double, platesKg: List<Double>): PlateLoad? {
    if (targetKg < barKg) return null
    var left = (targetKg - barKg) / 2
    val side = buildList {
        for (plate in platesKg.filter { it > 0 }.distinct().sortedDescending()) {
            val count = ((left + 1e-6) / plate).toInt()
            if (count > 0) {
                add(plate to count)
                left -= plate * count
            }
        }
    }
    val achieved = barKg + 2 * side.sumOf { it.first * it.second }
    return PlateLoad(side, achieved, targetKg - achieved)
}
