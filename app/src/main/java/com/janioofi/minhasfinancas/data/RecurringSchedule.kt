package com.janioofi.minhasfinancas.data

import java.time.LocalDate
import java.time.YearMonth

object RecurringSchedule {
    const val DAILY = "DAILY"
    const val WEEKLY = "WEEKLY"
    const val MONTHLY = "MONTHLY"
    const val YEARLY = "YEARLY"

    val frequencies = listOf(DAILY, WEEKLY, MONTHLY, YEARLY)

    fun label(frequency: String): String = when (frequency) {
        DAILY -> "Diária"
        WEEKLY -> "Semanal"
        MONTHLY -> "Mensal"
        YEARLY -> "Anual"
        else -> "Frequência inválida"
    }

    fun nextDate(current: LocalDate, frequency: String, anchorDate: LocalDate): LocalDate = when (frequency) {
        DAILY -> current.plusDays(1)
        WEEKLY -> current.plusWeeks(1)
        MONTHLY -> YearMonth.from(current).plusMonths(1)
            .atDay(anchorDate.dayOfMonth.coerceAtMost(YearMonth.from(current).plusMonths(1).lengthOfMonth()))
        YEARLY -> {
            val target = YearMonth.of(current.year + 1, anchorDate.month)
            target.atDay(anchorDate.dayOfMonth.coerceAtMost(target.lengthOfMonth()))
        }
        else -> error("Frequência recorrente inválida: $frequency")
    }
}
