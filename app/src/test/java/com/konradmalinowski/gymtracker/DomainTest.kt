package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.data.db.ExerciseRow
import com.konradmalinowski.gymtracker.data.repo.ExerciseFilter
import com.konradmalinowski.gymtracker.data.repo.filterExercises
import com.konradmalinowski.gymtracker.domain.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {
    private fun suggest(vararg reps: Int, weight: Double = 60.0, min: Int? = 8, max: Int? = 12, lower: Boolean = false, dumbbell: Boolean = false) =
        suggestNext(ProgressionInput(reps.map { SetValues(weight, it) }, min, max, lower, dumbbell, 2.5, 5.0))

    @Test
    fun `progression fills the rep range before adding weight`() {
        assertEquals(Suggestion(Advice.FIRST_TIME), suggest())
        assertEquals(Suggestion(Advice.ADD_REP, 60.0, 10), suggest(10, 9, 9))
        assertEquals(Suggestion(Advice.REPEAT, 60.0, 8), suggest(8, 7))
        assertEquals(Suggestion(Advice.INCREASE_WEIGHT, 62.5, 8), suggest(12, 12))
        assertEquals(Suggestion(Advice.INCREASE_WEIGHT, 65.0, 8), suggest(12, 12, lower = true))
    }

    @Test
    fun `dumbbells go up by a pair that exists`() {
        assertEquals(22.0, suggest(12, weight = 20.0, dumbbell = true).weightKg)
        assertEquals(24.0, suggest(12, weight = 22.0, dumbbell = true).weightKg)
    }

    @Test
    fun `plates load the largest first and report what is missing`() {
        val plates = listOf(20.0, 10.0, 5.0, 2.5, 1.25)
        assertEquals(PlateLoad(listOf(20.0 to 1, 10.0 to 1, 2.5 to 1), 85.0, 0.0), loadPlates(85.0, 20.0, plates))
        assertEquals(1.0, loadPlates(83.5, 20.0, plates)!!.deltaKg, 1e-9)
        assertNull(loadPlates(15.0, 20.0, plates))
        assertEquals(emptyList<Pair<Double, Int>>(), loadPlates(20.0, 20.0, plates)!!.perSide)
    }

    @Test
    fun `one rep max round trips and ignores sets it cannot estimate`() {
        for (formula in OneRmFormula.entries) {
            assertEquals(100.0, formula.weightFor(formula.estimate(100.0, 8), 8), 1e-9)
            assertEquals(100.0, formula.estimate(100.0, 1), 0.0)
        }
        assertEquals(116.666, estimateOneRm(SetType.NORMAL, 100.0, 5, OneRmFormula.EPLEY)!!, 0.001)
        assertNull(estimateOneRm(SetType.NORMAL, 100.0, 13, OneRmFormula.EPLEY))
        assertNull(estimateOneRm(SetType.WARMUP, 100.0, 5, OneRmFormula.EPLEY))
    }

    @Test
    fun `units display what plates can make`() {
        assertEquals("82.5 kg", WeightUnit.KG.format(82.5))
        assertEquals("135 lb", WeightUnit.LB.format(WeightUnit.LB.toKg(135.0)))
        assertEquals("1,234 kg", WeightUnit.KG.volume(1234.4))
        assertEquals(2.54, LengthUnit.IN.toCm(1.0), 1e-9)
    }

    @Test
    fun `numbers accept a comma and refuse nonsense`() {
        assertEquals(82.5, parseDecimal(" 82,5 ")!!, 0.0)
        listOf("", "-3", "NaN", "Infinity", "8 0").forEach { assertNull(it, parseDecimal(it)) }
        assertEquals(90, parseClock("90"))
        assertEquals(90, parseClock("1:30"))
        assertEquals(3750, parseClock("1:02:30"))
        listOf("", "1:", "-1", "1:2:3:4").forEach { assertNull(it, parseClock(it)) }
        assertEquals("1:02:30", formatClock(3750))
    }

    @Test
    fun `streak survives an unfinished today`() {
        val today = LocalDate.of(2026, 3, 1)
        val days = (1L..3L).map { today.minusDays(it) }.toSet()
        assertEquals(3, currentStreak(days, today))
        assertEquals(4, currentStreak(days + today, today))
        assertEquals(0, currentStreak(setOf(today.minusDays(2)), today))
    }

    @Test
    fun `one huge day does not flatten the heatmap`() {
        val start = LocalDate.of(2026, 1, 1)
        val levels = heatLevels(listOf(0.0, 10.0, 20.0, 30.0, 40.0, 9999.0).mapIndexed { i, v -> start.plusDays(i.toLong()) to v }.toMap())
        assertEquals(listOf(1, 1, 2, 3, 4), levels.toSortedMap().values.toList())
    }

    @Test
    fun `weekday masks`() {
        assertEquals("Every day", ALL_WEEKDAYS.weekdaysLabel())
        assertEquals("Mon, Wed", 0.toggleDay(0).toggleDay(2).weekdaysLabel())
        assertEquals("Weekends", 0b1100000.weekdaysLabel())
    }

    @Test
    fun `ids sort by time and are version 7`() {
        val ids = (1L..50L).map { newId(it * 1000) }
        assertEquals(ids.sorted(), ids)
        assertTrue(ids.all { it[14] == '7' && it[19] in "89ab" })
    }

    @Test
    fun `used exercises come before unused ones, favourites first`() {
        fun row(name: String, last: Long?, favorite: Boolean = false) =
            ExerciseRow(name, name, name.lowercase(), "seed", null, null, null, null, null, "weight_reps", "[]", favorite, last, null, null)
        val rows = listOf(row("Curl", null), row("Squat", 10), row("Row", 20), row("Dip", null, favorite = true))
        assertEquals(listOf("Dip", "Row", "Squat", "Curl"), filterExercises(rows, ExerciseFilter()).map { it.name })
        assertEquals(listOf("Squat"), filterExercises(rows, ExerciseFilter(query = "squ")).map { it.name })
    }

    @Test
    fun `search puts the closest names first and pictures before no pictures`() {
        fun row(name: String, images: String = "[]", other: String = "") =
            ExerciseRow(name, name, "${name.lowercase()} $other", "catalog", null, null, null, null, null, "weight_reps", images, false, null, null, null)
        val rows = listOf(row("Chin-Up", """["a"]""", "pull up"), row("Archer Pull Up"), row("Weighted Pull Up", """["b"]"""), row("Pull Up"))
        assertEquals(listOf("Pull Up", "Weighted Pull Up", "Archer Pull Up", "Chin-Up"), filterExercises(rows, ExerciseFilter(query = "pull up")).map { it.name })
    }
}
