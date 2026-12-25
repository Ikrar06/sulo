package dev.ikrar.sulo.core.time

import kotlin.test.Test
import kotlin.test.assertEquals

class ClockTest {
    private class FixedClock(private val now: Long, var zone: String) : Clock {
        override fun nowSeconds(): Long = now
        override fun timeZone(): String = zone
    }

    @Test
    fun theLocalDateFollowsTheZoneOfTheDevice() {
        // 13 November 2026, 17.00 UTC: already the 14th in Makassar.
        val clock = FixedClock(1_794_589_200, "Asia/Makassar")
        assertEquals("2026-11-14", clock.localDate())
        assertEquals(1, clock.localHour())
        clock.zone = "UTC"
        assertEquals("2026-11-13", clock.localDate())
        assertEquals(17, clock.localHour())
    }
}
