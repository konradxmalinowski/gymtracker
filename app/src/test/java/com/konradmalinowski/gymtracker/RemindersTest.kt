package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.domain.ALL_WEEKDAYS
import com.konradmalinowski.gymtracker.notifications.nextAtTime
import com.konradmalinowski.gymtracker.notifications.nextInterval
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemindersTest {
    private val wednesday = LocalDateTime.of(2026, 3, 4, 18, 0)

    @Test
    fun `a time that just passed moves to the next active day`() {
        assertEquals(wednesday.plusDays(1), nextAtTime(LocalTime.of(18, 0), ALL_WEEKDAYS, wednesday))
        assertEquals(wednesday.plusHours(1), nextAtTime(LocalTime.of(19, 0), ALL_WEEKDAYS, wednesday))
        assertEquals(wednesday.plusDays(7), nextAtTime(LocalTime.of(18, 0), 0b100, wednesday))
        assertNull(nextAtTime(LocalTime.of(18, 0), 0, wednesday))
    }

    @Test
    fun `intervals stay between 8 and 22`() {
        assertEquals(wednesday.plusHours(2), nextInterval(120, ALL_WEEKDAYS, wednesday))
        assertEquals(wednesday.plusDays(1).withHour(8), nextInterval(120, ALL_WEEKDAYS, wednesday.withHour(22)))
        assertNull(nextInterval(0, ALL_WEEKDAYS, wednesday))
    }
}
