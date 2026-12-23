package com.konradmalinowski.gymtracker

import com.konradmalinowski.gymtracker.update.Release
import com.konradmalinowski.gymtracker.update.isNewer
import com.konradmalinowski.gymtracker.update.parseRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    @Test
    fun versionsCompareByNumber() {
        assertTrue(isNewer("2.10.0", "2.9.1"))
        assertTrue(isNewer("3.0", "2.9.9"))
        assertTrue(isNewer("2.1.1", "2.1"))
        assertFalse(isNewer("2.1.0", "2.1"))
        assertFalse(isNewer("2.1.1", "2.1.1"))
        assertFalse(isNewer("2.1.1", "2.2.0"))
        assertFalse(isNewer("nightly", "2.2.0"))
    }

    @Test
    fun readsTheApkOfARelease() {
        val apk = """{"name":"GymTracker-2.3.0.apk","size":27362093,"digest":"sha256:ab12","browser_download_url":"https://example.com/a.apk"}"""
        val notes = """{"name":"notes.txt","size":3,"digest":null,"browser_download_url":"https://example.com/n.txt"}"""
        fun json(vararg assets: String) = """{"tag_name":"v2.3.0","html_url":"https://example.com/r","assets":[${assets.joinToString()}]}"""

        assertEquals(Release("2.3.0", "https://example.com/a.apk", 27362093, "ab12", "https://example.com/r"), parseRelease(json(notes, apk)))
        assertNull(parseRelease(json(notes)))
        assertNull(parseRelease(json(apk.replace("https:", "http:"))))
        assertNull(parseRelease(json(apk.replace("\"sha256:ab12\"", "null")))!!.sha256)
    }
}
