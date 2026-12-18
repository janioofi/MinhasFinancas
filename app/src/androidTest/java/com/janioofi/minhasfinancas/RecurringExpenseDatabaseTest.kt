package com.janioofi.minhasfinancas

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.janioofi.minhasfinancas.data.CategoryEntity
import com.janioofi.minhasfinancas.data.ExpensePaymentMethod
import com.janioofi.minhasfinancas.data.FinanceDatabase
import com.janioofi.minhasfinancas.data.RecurringExpenseEntity
import com.janioofi.minhasfinancas.data.RecurringOccurrenceEntity
import com.janioofi.minhasfinancas.data.RecurringSchedule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecurringExpenseDatabaseTest {
    private lateinit var context: Context
    private lateinit var database: FinanceDatabase

    @Before
    fun createDatabase() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun dueOccurrencesAreGeneratedOnceAndCreateOneExpenseOnlyAfterConfirmation() = runBlocking {
        val dao = database.dao()
        dao.upsertCategory(CategoryEntity("home", "Casa", colorHex = "#123456"))
        dao.upsertRecurringExpense(
            recurring(
                start = "2026-12-01",
                next = "2026-12-01",
                frequency = RecurringSchedule.MONTHLY
            )
        )

        dao.generateDueRecurringOccurrences("2026-12-17")
        val pendingOnce = dao.pendingRecurringOccurrences().first()
        assertEquals(listOf("2026-12-01"), pendingOnce.map { it.occurrenceDate })

        dao.generateDueRecurringOccurrences("2026-12-17")
        assertEquals(1, dao.pendingRecurringOccurrences().first().size)
        assertTrue(dao.confirmRecurringOccurrence(pendingOnce.single().id))
        assertFalse(dao.confirmRecurringOccurrence(pendingOnce.single().id))

        val expenses = dao.activeExpenses().first()
        assertEquals(1, expenses.size)
        assertEquals("2026-12-01", expenses.single().expenseDate)
        assertEquals("Casa", dao.categoryById(expenses.single().categoryId)?.name)
        assertTrue(dao.pendingRecurringOccurrences().first().isEmpty())
    }

    @Test
    fun skippedOccurrenceDoesNotCreateExpenseAndNextDueDateIsStillGenerated() = runBlocking {
        val dao = database.dao()
        dao.upsertCategory(CategoryEntity("home", "Casa", colorHex = "#123456"))
        dao.upsertRecurringExpense(
            recurring(
                start = "2026-12-01",
                next = "2026-12-01",
                frequency = RecurringSchedule.WEEKLY
            )
        )

        dao.generateDueRecurringOccurrences("2026-12-17")
        val pending = dao.pendingRecurringOccurrences().first()
        assertEquals(listOf("2026-12-01", "2026-12-08", "2026-12-15"), pending.map { it.occurrenceDate })
        assertTrue(dao.skipRecurringOccurrence(pending.first().id))
        assertFalse(dao.skipRecurringOccurrence(pending.first().id))
        assertTrue(dao.confirmRecurringOccurrence(pending.last().id))
        assertEquals(1, dao.activeExpenses().first().size)
    }

    @Test
    fun endDateStopsGenerationAndDeactivatesRecurrence() = runBlocking {
        val dao = database.dao()
        dao.upsertCategory(CategoryEntity("home", "Casa", colorHex = "#123456"))
        dao.upsertRecurringExpense(
            recurring(
                start = "2026-12-01",
                next = "2026-12-01",
                end = "2026-12-10",
                frequency = RecurringSchedule.WEEKLY
            )
        )

        dao.generateDueRecurringOccurrences("2026-12-30")

        assertEquals(listOf("2026-12-01", "2026-12-08"), dao.pendingRecurringOccurrences().first().map { it.occurrenceDate })
        assertTrue(dao.activeRecurringExpenses().isEmpty())
    }

    private fun recurring(
        start: String,
        next: String,
        frequency: String,
        end: String? = null
    ) = RecurringExpenseEntity(
        id = "internet",
        categoryId = "home",
        title = "Internet",
        description = "Conta mensal",
        amountCents = 12990L,
        paymentMethod = ExpensePaymentMethod.PIX,
        installmentCount = 1,
        frequency = frequency,
        startDate = start,
        endDate = end,
        nextDate = next
    )
}
