package com.flaxbytz.newyear

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class NewYearClockTest {
    private val utc = ZoneId.of("UTC")

    @Test
    fun januaryFirstTargetsCurrentYearUntilMarkedFinished() {
        val newYear = Instant.parse("2027-01-01T00:00:00Z")
        assertEquals(2027, NewYearClock.targetYear(newYear, zone = utc))
        assertEquals(2028, NewYearClock.targetYear(newYear, finishedYear = 2027, zone = utc))
    }

    @Test
    fun decemberThirtyFirstTargetsFollowingYear() {
        val newYearsEve = Instant.parse("2026-12-31T23:59:59Z")
        assertEquals(2027, NewYearClock.targetYear(newYearsEve, zone = utc))
    }

    @Test
    fun startOfUsesRequestedTimeZone() {
        val start = NewYearClock.startOf(2027, ZoneId.of("Asia/Jakarta"))
        assertEquals(Instant.parse("2026-12-31T17:00:00Z"), start)
    }
}
