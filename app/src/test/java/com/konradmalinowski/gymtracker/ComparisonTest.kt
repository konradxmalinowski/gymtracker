package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.domain.SetTurn
import com.konradmalinowski.gymtracker.domain.SetValues
import com.konradmalinowski.gymtracker.domain.TrackingType
import com.konradmalinowski.gymtracker.domain.WeightUnit
import com.konradmalinowski.gymtracker.domain.axisSteps
import com.konradmalinowski.gymtracker.domain.nextSet
import com.konradmalinowski.gymtracker.domain.percentChange
import com.konradmalinowski.gymtracker.domain.setDelta
import com.konradmalinowski.gymtracker.domain.signedPercent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComparisonTest {
    private fun delta(now: SetValues, before: SetValues, tracking: TrackingType = TrackingType.WEIGHT_REPS, unit: WeightUnit = WeightUnit.KG) = setDelta(now, before, tracking, unit)

    @Test
    fun `a set delta lists every value that moved`() {
        assertNull(delta(SetValues(80.0, 8), SetValues(80.0, 8)))
        assertEquals("+2.5 kg", delta(SetValues(82.5, 8), SetValues(80.0, 8)))
        assertEquals("+5 kg, \u22122 reps", delta(SetValues(85.0, 6), SetValues(80.0, 8)))
        assertEquals("+1 rep", delta(SetValues(null, 9), SetValues(null, 8)))
        assertEquals("+0:15", delta(SetValues(durationSeconds = 75), SetValues(durationSeconds = 60), TrackingType.DURATION))
    }

    @Test
    fun `percent change needs something to compare with`() {
        assertNull(percentChange(10.0, 0.0))
        assertEquals(50, percentChange(15.0, 10.0))
        assertEquals("+50%", signedPercent(50))
        assertEquals("\u221220%", signedPercent(-20))
    }

    @Test
    fun `axis lines are round and cover the highest bar`() {
        assertEquals(listOf(5000.0, 10000.0, 15000.0), axisSteps(12_500.0))
        assertEquals(listOf(1.0, 2.0, 3.0), axisSteps(3.0, whole = true))
        assertEquals(listOf(1.0), axisSteps(1.0, whole = true))
        assertEquals(emptyList<Double>(), axisSteps(0.0))
    }

    @Test
    fun `the next set follows drops, supersets and the exercise trained last`() {
        fun set(id: String, entry: String, at: Long? = null, drop: Boolean = false) = SetTurn(id, entry, drop, at)
        assertEquals("a1", nextSet(listOf(set("a1", "a"), set("b1", "b")), null))
        assertEquals("a2", nextSet(listOf(set("a1", "a", 1), set("a2", "a", drop = true), set("b1", "b")), "b"))
        assertEquals("b1", nextSet(listOf(set("a1", "a", 1), set("a2", "a"), set("b1", "b")), "b"))
        assertEquals("b2", nextSet(listOf(set("a1", "a"), set("b1", "b", 1), set("b2", "b"), set("c1", "c")), null))
        assertEquals("c1", nextSet(listOf(set("a1", "a"), set("b1", "b", 1), set("c1", "c")), null))
        assertEquals("a1", nextSet(listOf(set("a1", "a"), set("b1", "b", 1)), null))
        assertNull(nextSet(listOf(set("a1", "a", 1)), null))
    }
}
