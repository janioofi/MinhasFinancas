package com.janioofi.minhasfinancas.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

class FinanceViewModel(private val repository: FinanceRepository) : ViewModel() {
    val expenses = repository.expenses
    val categories = repository.allCategories
    val creditCards = repository.creditCards
    val cardPayments = repository.cardPayments
    val monthlyBudgets = repository.monthlyBudgets
    val recurringExpenses = repository.recurringExpenses
    val pendingRecurringOccurrences = repository.pendingRecurringOccurrences

    suspend fun testDatabaseConnection(settings: PostgresSettings, password: String): String {
        val secret = password.toCharArray()
        return try {
            PostgresDirectClient(settings, secret).testConnection()
        } finally {
            secret.fill('\u0000')
        }
    }

    suspend fun synchronize(settings: PostgresSettings, password: String): SyncSummary {
        val secret = password.toCharArray()
        return try {
            repository.synchronize(PostgresDirectClient(settings, secret))
        } finally {
            secret.fill('\u0000')
        }
    }

    suspend fun addCategory(name: String, colorHex: String, iconKey: String) =
        repository.addCategory(name, colorHex, iconKey)

    suspend fun updateCategory(id: String, name: String, colorHex: String, iconKey: String) =
        repository.updateCategory(id, name, colorHex, iconKey)

    fun archiveCategory(id: String) {
        viewModelScope.launch { repository.archiveCategory(id) }
    }

    fun restoreCategory(id: String) {
        viewModelScope.launch { repository.restoreCategory(id) }
    }

    suspend fun addExpense(
        categoryId: String,
        title: String,
        description: String,
        amountCents: Long,
        date: String,
        paymentMethod: String = ExpensePaymentMethod.UNKNOWN,
        installmentCount: Int = 1
    ) = repository.addExpense(categoryId, title, description, amountCents, date, paymentMethod, installmentCount)

    suspend fun updateExpense(
        id: String,
        categoryId: String,
        title: String,
        description: String,
        amountCents: Long,
        date: String,
        paymentMethod: String,
        installmentCount: Int
    ) = repository.updateExpense(id, categoryId, title, description, amountCents, date, paymentMethod, installmentCount)

    fun deleteExpense(id: String) {
        viewModelScope.launch { repository.deleteExpense(id) }
    }

    suspend fun saveMonthlyBudget(month: String, categoryId: String?, limitCents: Long) =
        repository.saveMonthlyBudget(month, categoryId, limitCents)

    fun deleteMonthlyBudget(id: String) {
        viewModelScope.launch { repository.deleteMonthlyBudget(id) }
    }

    suspend fun saveRecurringExpense(
        id: String?,
        categoryId: String,
        title: String,
        description: String,
        amountCents: Long,
        paymentMethod: String,
        installmentCount: Int,
        frequency: String,
        startDate: String,
        endDate: String?
    ) = repository.saveRecurringExpense(id, categoryId, title, description, amountCents, paymentMethod, installmentCount, frequency, startDate, endDate)

    suspend fun generateDueRecurringOccurrences(today: java.time.LocalDate = java.time.LocalDate.now()) =
        repository.generateDueRecurringOccurrences(today)

    suspend fun confirmRecurringOccurrence(id: String) = repository.confirmRecurringOccurrence(id)
    suspend fun skipRecurringOccurrence(id: String) = repository.skipRecurringOccurrence(id)
    fun setRecurringExpenseActive(id: String, active: Boolean) {
        viewModelScope.launch { repository.setRecurringExpenseActive(id, active) }
    }
    fun deleteRecurringExpense(id: String) {
        viewModelScope.launch { repository.deleteRecurringExpense(id) }
    }

    suspend fun addCreditCard(name: String) = repository.addCreditCard(name)
    suspend fun updateCreditCard(id: String, name: String) = repository.updateCreditCard(id, name)
    fun archiveCreditCard(id: String) { viewModelScope.launch { repository.archiveCreditCard(id) } }
    fun restoreCreditCard(id: String) { viewModelScope.launch { repository.restoreCreditCard(id) } }
    suspend fun addCardPayment(cardId: String, amountCents: Long, paidDate: String) =
        repository.addCardPayment(cardId, amountCents, paidDate)
    suspend fun updateCardPayment(id: String, amountCents: Long, paidDate: String) =
        repository.updateCardPayment(id, amountCents, paidDate)
}

class FinanceViewModelFactory(private val repository: FinanceRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FinanceViewModel::class.java))
        return FinanceViewModel(repository) as T
    }
}
