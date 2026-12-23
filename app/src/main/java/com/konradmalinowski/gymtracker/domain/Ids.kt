package com.konradmalinowski.gymtracker.domain

import java.security.SecureRandom
import java.util.UUID

private val random = SecureRandom()

/** UUIDv7: time ordered, and the format every existing row already uses. */
fun newId(now: Long = System.currentTimeMillis()): String {
    val high = (now shl 16) or 0x7000L or (random.nextLong() and 0x0FFFL)
    val low = (random.nextLong() and 0x3FFFFFFFFFFFFFFFL) or Long.MIN_VALUE
    return UUID(high, low).toString()
}
