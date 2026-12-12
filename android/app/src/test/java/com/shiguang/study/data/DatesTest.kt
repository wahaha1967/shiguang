package com.shiguang.study.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class DatesTest {

    @Test
    fun `month keeps the year and month of an ISO date`() {
        assertEquals(YearMonth.of(2026, 12), Dates.month("2026-12-12"))
        assertEquals(YearMonth.of(2026, 1), Dates.month("2026-01-31"))
    }

    @Test
    fun `pretty keeps the desktop wording`() {
        assertEquals("12月12日", Dates.pretty("2026-12-12"))
    }

    @Test
    fun `addDays crosses month and year boundaries`() {
        assertEquals("2027-01-01", Dates.addDays("2026-12-31", 1))
        assertEquals("2026-02-28", Dates.addDays("2026-03-01", -1))
    }

    @Test
    fun `valid rejects impossible dates`() {
        assertEquals(true, Dates.valid("2026-02-28"))
        assertEquals(false, Dates.valid("2026-02-30"))
        assertEquals(false, Dates.valid("2026/12/12"))
    }
}
