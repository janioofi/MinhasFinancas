package com.janioofi.minhasfinancas.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

class FinanceViewModel(private val repository: FinanceRepository) : ViewModel() {
    val expenses = repository.expenses
    val categories = repository.allCategories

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

    suspend fun addExpense(categoryId: String, title: String, description: String, amountCents: Long, date: String) =
        repository.addExpense(categoryId, title, description, amountCents, date)

    suspend fun updateExpense(id: String, categoryId: String, title: String, description: String, amountCents: Long, date: String) =
        repository.updateExpense(id, categoryId, title, description, amountCents, date)

    fun deleteExpense(id: String) {
        viewModelScope.launch { repository.deleteExpense(id) }
    }
}

class FinanceViewModelFactory(private val repository: FinanceRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FinanceViewModel::class.java))
        return FinanceViewModel(repository) as T
    }
}
