package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.ui.lock.AppLock
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockTest {
    @Test
    fun `the app locks after five minutes away`() {
        assertFalse("a fresh start is locked", AppLock.open)
        AppLock.unlock()
        AppLock.onLeave(1_000)
        AppLock.onReturn(1_000 + 299_999)
        assertTrue("a short break keeps it open", AppLock.open)
        AppLock.onLeave(1_000)
        AppLock.onReturn(1_000 + 300_000)
        assertFalse(AppLock.open)
    }
}
