package com.janioofi.minhasfinancas

import com.janioofi.minhasfinancas.data.RecurringSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class RecurringScheduleTest {
    @Test
    fun advancesDailyAndWeeklyOccurrences() {
        assertEquals(
            LocalDate.parse("2026-12-18"),
            RecurringSchedule.nextDate(LocalDate.parse("2026-12-17"), RecurringSchedule.DAILY, LocalDate.parse("2026-12-17"))
        )
        assertEquals(
            LocalDate.parse("2026-12-24"),
            RecurringSchedule.nextDate(LocalDate.parse("2026-12-17"), RecurringSchedule.WEEKLY, LocalDate.parse("2026-12-17"))
        )
    }

    @Test
    fun monthlyScheduleKeepsAnchorDayAcrossShortMonths() {
        val anchor = LocalDate.parse("2026-01-31")

        assertEquals(LocalDate.parse("2026-02-28"), RecurringSchedule.nextDate(anchor, RecurringSchedule.MONTHLY, anchor))
        assertEquals(LocalDate.parse("2026-03-31"), RecurringSchedule.nextDate(LocalDate.parse("2026-02-28"), RecurringSchedule.MONTHLY, anchor))
    }

    @Test
    fun yearlyScheduleHandlesLeapDayByClampingToLastValidDay() {
        val anchor = LocalDate.parse("2024-02-29")

        assertEquals(LocalDate.parse("2025-02-28"), RecurringSchedule.nextDate(anchor, RecurringSchedule.YEARLY, anchor))
        assertEquals(LocalDate.parse("2028-02-29"), RecurringSchedule.nextDate(LocalDate.parse("2027-02-28"), RecurringSchedule.YEARLY, anchor))
    }

    @Test
    fun allSupportedFrequenciesHavePortugueseLabels() {
        assertEquals("Diária", RecurringSchedule.label(RecurringSchedule.DAILY))
        assertEquals("Semanal", RecurringSchedule.label(RecurringSchedule.WEEKLY))
        assertEquals("Mensal", RecurringSchedule.label(RecurringSchedule.MONTHLY))
        assertEquals("Anual", RecurringSchedule.label(RecurringSchedule.YEARLY))
        assertEquals("Frequência inválida", RecurringSchedule.label("UNKNOWN"))
    }

    @Test
    fun rejectsUnsupportedFrequencyWhenCalculatingNextDate() {
        assertThrows(IllegalStateException::class.java) {
            RecurringSchedule.nextDate(
                LocalDate.parse("2026-12-17"),
                "BIWEEKLY",
                LocalDate.parse("2026-12-17")
            )
        }
    }

    @Test
    fun dailyScheduleRemainsSequentialAcrossYearBoundary() {
        val anchor = LocalDate.parse("2026-12-31")

        assertEquals(
            LocalDate.parse("2027-01-01"),
            RecurringSchedule.nextDate(anchor, RecurringSchedule.DAILY, anchor)
        )
    }
}
