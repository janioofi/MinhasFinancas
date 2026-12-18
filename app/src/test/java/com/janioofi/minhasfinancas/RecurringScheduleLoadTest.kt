package com.janioofi.minhasfinancas

import com.janioofi.minhasfinancas.data.RecurringSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecurringScheduleLoadTest {
    @Test
    fun computesLargeDailyScheduleWithoutMissingOrDuplicatingDates() {
        val count = 100_000
        val anchor = LocalDate.parse("2000-01-01")
        var current = anchor
        val dates = HashSet<LocalDate>(count)

        repeat(count) {
            assertTrue(dates.add(current))
            current = RecurringSchedule.nextDate(current, RecurringSchedule.DAILY, anchor)
        }

        assertEquals(count, dates.size)
        assertEquals(anchor.plusDays(count.toLong()), current)
    }

    @Test
    fun computesLongRunningMonthlyScheduleWithAnchorDayPreserved() {
        val anchor = LocalDate.parse("2024-01-31")
        var current = anchor

        repeat(1_200) {
            current = RecurringSchedule.nextDate(current, RecurringSchedule.MONTHLY, anchor)
        }

        assertEquals(LocalDate.parse("2124-01-31"), current)
    }
}
