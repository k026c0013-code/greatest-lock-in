package io.github.k026c0013code.gli.data.repository

import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Test

class DaysMaskTest {
    @Test fun `monday is bit 0 and sunday is bit 6`() {
        assertEquals(1, DaysMask.encode(setOf(DayOfWeek.MONDAY)))
        assertEquals(64, DaysMask.encode(setOf(DayOfWeek.SUNDAY)))
        assertEquals(127, DaysMask.encode(DayOfWeek.entries.toSet()))
    }

    @Test fun `round trip for all 128 subsets`() {
        for (mask in 0 until 128) assertEquals(mask, DaysMask.encode(DaysMask.decode(mask)))
    }
}
