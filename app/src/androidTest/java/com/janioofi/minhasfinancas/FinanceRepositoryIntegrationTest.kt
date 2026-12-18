package com.janioofi.minhasfinancas

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.janioofi.minhasfinancas.data.ExpensePaymentMethod
import com.janioofi.minhasfinancas.data.FinanceDatabase
import com.janioofi.minhasfinancas.data.FinanceRepository
import com.janioofi.minhasfinancas.data.RecurringSchedule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinanceRepositoryIntegrationTest {
    private lateinit var context: Context
    private lateinit var database: FinanceDatabase
    private lateinit var repository: FinanceRepository

    @Before
    fun createRepository() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FinanceRepository(database.dao())
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun categoryCreationTrimsNamesAndRejectsCaseInsensitiveDuplicates() = runBlocking {
        assertNull(repository.addCategory("  Transporte  ", "#123456"))
        assertNotNull(repository.addCategory("transporte", "#654321"))

        val categories = repository.allCategories.first()
        assertEquals(1, categories.size)
        assertEquals("Transporte", categories.single().name)
    }

    @Test
    fun expenseCreationValidatesMoneyTitleDateAndInstallments() = runBlocking {
        repository.addCategory("Casa", "#123456")
        val categoryId = repository.allCategories.first().single().id

        assertNotNull(repository.addExpense(categoryId, "Luz", "", 0, "2026-12-01", ExpensePaymentMethod.PIX))
        assertNotNull(repository.addExpense(categoryId, " ", "", 1000, "2026-12-01", ExpensePaymentMethod.PIX))
        assertNotNull(repository.addExpense(categoryId, "Luz", "", 1000, "data-inválida", ExpensePaymentMethod.PIX))
        assertNotNull(repository.addExpense(categoryId, "Luz", "", 1000, "2026-12-01", "UNKNOWN_METHOD"))
        assertNotNull(repository.addExpense(categoryId, "Luz", "", 1000, "2026-12-01", ExpensePaymentMethod.CREDIT_INSTALLMENTS, 1))
        assertNotNull(repository.addExpense(categoryId, "Luz", "", 1000, "2026-12-01", ExpensePaymentMethod.PIX, 2))
        assertNull(repository.addExpense(categoryId, "Luz", "", 1000, "2026-12-01", ExpensePaymentMethod.CREDIT_INSTALLMENTS, 2))

        val expense = database.dao().activeExpenses().first().single()
        assertEquals(1000L, expense.amountCents)
        assertEquals(2, expense.installmentCount)
        assertEquals(ExpensePaymentMethod.CREDIT_INSTALLMENTS, expense.paymentMethod)
    }

    @Test
    fun deletingExpenseSoftDeletesAndRemovesItFromActiveHistory() = runBlocking {
        repository.addCategory("Casa", "#123456")
        val categoryId = repository.allCategories.first().single().id
        assertNull(repository.addExpense(categoryId, "Internet", "", 12990, "2026-12-01", ExpensePaymentMethod.PIX))

        val expense = database.dao().activeExpenses().first().single()
        repository.deleteExpense(expense.id)

        assertTrue(database.dao().activeExpenses().first().isEmpty())
        assertNotNull(database.dao().expenseById(expense.id)?.deletedAt)
        assertEquals(1, database.dao().allExpensesForSync().size)
    }

    @Test
    fun monthlyBudgetValidatesPeriodLimitAndCategoryThenCanBeDeleted() = runBlocking {
        repository.addCategory("Alimentação", "#123456")
        val categoryId = repository.allCategories.first().single().id

        assertNotNull(repository.saveMonthlyBudget("dezembro", null, 100000))
        assertNotNull(repository.saveMonthlyBudget("2026-12", categoryId, 0))
        assertNull(repository.saveMonthlyBudget("2026-12", categoryId, 80000))
        assertNull(repository.saveMonthlyBudget("2026-12", null, 150000))
        assertEquals(2, repository.monthlyBudgets.first().size)

        repository.deleteMonthlyBudget("2026-12|$categoryId")
        assertEquals(1, repository.monthlyBudgets.first().size)
    }

    @Test
    fun recurringExpenseValidationRejectsInvalidPeriodAndAcceptsValidSchedule() = runBlocking {
        repository.addCategory("Moradia", "#123456")
        val categoryId = repository.allCategories.first().single().id

        assertNotNull(repository.saveRecurringExpense(null, categoryId, "Aluguel", "", 150000, ExpensePaymentMethod.PIX, 1, "BIWEEKLY", "2026-12-01", null))
        assertNotNull(repository.saveRecurringExpense(null, categoryId, "Aluguel", "", 150000, ExpensePaymentMethod.PIX, 1, RecurringSchedule.MONTHLY, "2026-12-01", "2026-11-30"))
        assertNull(repository.saveRecurringExpense(null, categoryId, "Aluguel", "", 150000, ExpensePaymentMethod.PIX, 1, RecurringSchedule.MONTHLY, "2026-12-01", null))
        assertEquals(1, repository.recurringExpenses.first().size)
    }
}
