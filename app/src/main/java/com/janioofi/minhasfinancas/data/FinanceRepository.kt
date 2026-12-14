package com.janioofi.minhasfinancas.data

import java.util.UUID
import java.time.LocalDate

class FinanceRepository(private val dao: FinanceDao) {
    val categories = dao.activeCategories()
    val allCategories = dao.allCategories()
    val expenses = dao.activeExpenses()

    suspend fun synchronize(client: PostgresDirectClient): SyncSummary = client.synchronize(dao)

    suspend fun addCategory(name: String, colorHex: String, iconKey: String = "category"): String? {
        val normalizedName = name.trim()
        if (normalizedName.isBlank() || normalizedName.length > 60) return "O nome deve ter entre 1 e 60 caracteres."
        if (dao.categoryNameCount(normalizedName) > 0) return "Já existe uma categoria com esse nome."
        dao.upsertCategory(CategoryEntity(UUID.randomUUID().toString(), normalizedName, iconKey = iconKey, colorHex = colorHex))
        return null
    }
    suspend fun updateCategory(id: String, name: String, colorHex: String, iconKey: String): String? {
        val normalizedName = name.trim()
        if (normalizedName.isBlank() || normalizedName.length > 60) return "O nome deve ter entre 1 e 60 caracteres."
        if (dao.categoryNameCount(normalizedName, id) > 0) return "Já existe uma categoria com esse nome."
        dao.updateCategory(id, normalizedName, colorHex, iconKey)
        return null
    }
    suspend fun archiveCategory(id: String) = dao.setCategoryArchived(id, true)
    suspend fun restoreCategory(id: String) = dao.setCategoryArchived(id, false)
    suspend fun addExpense(categoryId: String, title: String, description: String, amountCents: Long, date: String): String? {
        val validation = validateExpense(title, description, amountCents, date)
        if (validation != null) return validation
        dao.upsertExpense(ExpenseEntity(UUID.randomUUID().toString(), categoryId, title.trim(), description.trim(), amountCents, date))
        return null
    }
    suspend fun updateExpense(id: String, categoryId: String, title: String, description: String, amountCents: Long, date: String): String? {
        val validation = validateExpense(title, description, amountCents, date)
        if (validation != null) return validation
        dao.updateExpense(id, categoryId, title.trim(), description.trim(), amountCents, date)
        return null
    }
    suspend fun deleteExpense(id: String) = dao.softDeleteExpense(id)

    private fun validateExpense(title: String, description: String, amountCents: Long, date: String): String? {
        if (amountCents <= 0) return "O valor deve ser maior que zero."
        if (title.isBlank() || title.trim().length > 120) return "O título é obrigatório e deve ter até 120 caracteres."
        if (description.length > 1000) return "A descrição deve ter até 1.000 caracteres."
        if (runCatching { LocalDate.parse(date) }.isFailure) return "Informe uma data válida no formato AAAA-MM-DD."
        return null
    }
}
