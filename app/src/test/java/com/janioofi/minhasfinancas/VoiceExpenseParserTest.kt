package com.janioofi.minhasfinancas

import com.janioofi.minhasfinancas.data.CategoryEntity
import com.janioofi.minhasfinancas.data.VoiceExpenseParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class VoiceExpenseParserTest {
    private val categories = listOf(
        CategoryEntity("food", "Alimentação", colorHex = "#12A594"),
        CategoryEntity("transport", "Transporte", colorHex = "#4F8DF7")
    )

    @Test
    fun parsesAmountDateCategoryAndTitleFromPortugueseSpeech() {
        val parsed = VoiceExpenseParser.parse(
            "Gastei 42,50 reais ontem no mercado categoria Alimentação",
            categories,
            LocalDate.of(2026, 12, 14)
        )

        assertEquals("Mercado", parsed.title)
        assertEquals(4250L, parsed.amountCents)
        assertEquals("2026-12-13", parsed.date)
        assertEquals("food", parsed.categoryId)
    }

    @Test
    fun parsesSpokenWholeAmountAndKeepsMissingCategoryForReview() {
        val parsed = VoiceExpenseParser.parse(
            "Paguei cinquenta reais no cinema hoje",
            categories,
            LocalDate.of(2026, 12, 14)
        )

        assertEquals("Cinema", parsed.title)
        assertEquals(5000L, parsed.amountCents)
        assertEquals("2026-12-14", parsed.date)
        assertEquals(null, parsed.categoryId)
    }

    @Test
    fun parsesSpokenThousandsAndBrazilianThousandsSeparator() {
        val spoken = VoiceExpenseParser.parse("mercado mil e quinhentos reais hoje", categories)
        val numeric = VoiceExpenseParser.parse("mercado R$ 1.250,75 hoje", categories)

        assertEquals(150000L, spoken.amountCents)
        assertEquals(125075L, numeric.amountCents)
    }

    @Test
    fun parsesSpokenCalendarDateWithoutMistakingTheDayForTheAmount() {
        val parsed = VoiceExpenseParser.parse(
            "paguei 25 reais na padaria dia 13 de dezembro",
            categories,
            LocalDate.of(2026, 12, 14)
        )

        assertEquals(2500L, parsed.amountCents)
        assertEquals("2026-12-13", parsed.date)
        assertEquals("Padaria", parsed.title)
    }

    @Test
    fun prefersLongestMatchingCategoryName() {
        val nestedCategories = categories + listOf(
            CategoryEntity("market", "Mercado", colorHex = "#FF0000"),
            CategoryEntity("organic-market", "Mercado orgânico", colorHex = "#00FF00")
        )

        val parsed = VoiceExpenseParser.parse("mercado orgânico 35 reais hoje", nestedCategories, LocalDate.parse("2026-12-17"))

        assertEquals("organic-market", parsed.categoryId)
        assertEquals(3500L, parsed.amountCents)
        assertEquals("", parsed.title)
    }

    @Test
    fun ignoresArchivedCategoriesAndAcceptsAccentlessSpokenName() {
        val withArchived = categories + CategoryEntity(
            "archived",
            "Saúde",
            colorHex = "#FF0000",
            isArchived = true
        )

        val parsed = VoiceExpenseParser.parse(
            "paguei 18 reais na farmacia categoria Saude hoje",
            withArchived,
            LocalDate.parse("2026-12-17")
        )

        assertEquals(null, parsed.categoryId)
        assertEquals(1800L, parsed.amountCents)
        assertEquals("Farmacia saude", parsed.title)
    }

    @Test
    fun parsesRelativeDatesAndDoesNotInventMissingAmount() {
        val reference = LocalDate.parse("2026-12-17")

        val tomorrow = VoiceExpenseParser.parse("cinema depois de amanha", categories, reference)
        val missingAmount = VoiceExpenseParser.parse("paguei no mercado ontem", categories, reference)

        assertEquals("2026-12-19", tomorrow.date)
        assertEquals(null, tomorrow.amountCents)
        assertEquals("2026-12-16", missingAmount.date)
        assertEquals(null, missingAmount.amountCents)
    }

    @Test
    fun invalidCalendarDateDoesNotCrashParser() {
        val parsed = VoiceExpenseParser.parse(
            "paguei 10 reais dia 31 de fevereiro",
            categories,
            LocalDate.parse("2026-12-17")
        )

        assertEquals(1000L, parsed.amountCents)
        assertEquals(null, parsed.date)
    }
}
