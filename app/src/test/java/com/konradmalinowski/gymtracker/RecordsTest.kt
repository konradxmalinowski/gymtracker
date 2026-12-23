package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.data.db.SetEntity
import com.konradmalinowski.gymtracker.data.repo.orderSets
import com.konradmalinowski.gymtracker.data.repo.replayRecords
import com.konradmalinowski.gymtracker.data.repo.setLabels
import com.konradmalinowski.gymtracker.domain.OneRmFormula
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordsTest {
    private fun set(id: String, weight: Double?, reps: Int?, type: String = "normal", index: Int = 0, parent: String? = null, at: Long = index.toLong()) = SetEntity(
        id = id, sessionExerciseId = "e", sessionId = "s", exerciseId = "x", setIndex = index, setType = type, parentSetId = parent,
        weightKg = weight, reps = reps, isCompleted = true, performedAt = at, createdAt = at, updatedAt = at,
    )

    private fun replay(vararg sets: SetEntity) = replayRecords("x", sets.toList(), OneRmFormula.EPLEY, 0)

    @Test
    fun `a heavier set replaces the record and keeps the old one as history`() {
        val weights = replay(set("a", 100.0, 5), set("b", 105.0, 3)).filter { it.recordType == "max_weight" }
        assertEquals(listOf(false, true), weights.map { it.isCurrent })
        assertEquals(105.0, weights.last().value, 0.0)
        assertEquals(100.0, weights.last().previousValue!!, 0.0)
    }

    @Test
    fun `an equal set is not a record`() {
        val records = replay(set("a", 100.0, 5), set("b", 100.0, 5))
        assertTrue(records.all { it.workoutSetId == "a" && it.isCurrent })
    }

    @Test
    fun `warm-ups drops and assisted sets never count`() {
        assertTrue(replay(set("a", 200.0, 5, "warmup"), set("b", 200.0, 5, "drop"), set("c", 200.0, 5, "assisted")).isEmpty())
    }

    @Test
    fun `rep buckets are tracked separately`() {
        val buckets = replay(set("a", 100.0, 5), set("b", 90.0, 8), set("c", 95.0, 6)).filter { it.recordType == "weight_at_reps" }
        assertEquals(mapOf(5 to 100.0, 8 to 90.0), buckets.associate { it.repBucket to it.value })
    }

    @Test
    fun `drops follow their parent`() {
        val ordered = orderSets(listOf(set("d2", 60.0, 8, "drop", 0, "a", 5), set("b", 100.0, 5, index = 1), set("d1", 80.0, 8, "drop", 0, "a", 4), set("a", 100.0, 5)))
        assertEquals(listOf("a", "d1", "d2", "b"), ordered.map { it.id })
        assertEquals(listOf("1", "1.1", "1.2", "2"), setLabels(ordered).values.toList())
    }
}
