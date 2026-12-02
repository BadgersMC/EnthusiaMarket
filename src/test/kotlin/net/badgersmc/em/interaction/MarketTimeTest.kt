package net.badgersmc.em.interaction

import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class MarketTimeTest {
    @Test
    fun `timestamps name the month and timezone and omit technical precision`() {
        assertEquals("Dec 3, 2026 at 4:11 AM UTC", MarketTime.dateTime(Instant.parse("2026-12-03T04:11:08.234Z")))
        assertEquals("after the first bid", MarketTime.dateTime(Instant.MAX))
    }

    @Test
    fun `durations show named units`() {
        assertEquals("1 hour", MarketTime.duration(Duration.parse("PT1H")))
        assertEquals("1 day, 2 hours, 3 minutes", MarketTime.duration(Duration.parse("P1DT2H3M")))
        assertEquals("0 seconds", MarketTime.duration(Duration.ZERO))
    }
}
