package com.janioofi.minhasfinancas.data

import java.util.UUID
import java.time.LocalDate

class FinanceRepository(private val dao: FinanceDao) {
    val categories = dao.activeCategories()
    val allCategories = dao.allCategories()
    val expenses = dao.activeExpenses()
    val creditCards = dao.allCreditCards()
    val cardPayments = dao.allCardPayments()
    val monthlyBudgets = dao.allMonthlyBudgets()
    val recurringExpenses = dao.allRecurringExpenses()
    val pendingRecurringOccurrences = dao.pendingRecurringOccurrences()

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
    suspend fun addExpense(
        categoryId: String,
        title: String,
        description: String,
        amountCents: Long,
        date: String,
        paymentMethod: String = ExpensePaymentMethod.UNKNOWN,
        installmentCount: Int = 1
    ): String? {
        val validation = validateExpense(title, description, amountCents, date, paymentMethod, installmentCount)
        if (validation != null) return validation
        dao.upsertExpense(
            ExpenseEntity(
                id = UUID.randomUUID().toString(),
                categoryId = categoryId,
                title = title.trim(),
                description = description.trim(),
                amountCents = amountCents,
                expenseDate = date,
                paymentMethod = paymentMethod,
                installmentCount = installmentCount
            )
        )
        return null
    }
    suspend fun updateExpense(
        id: String,
        categoryId: String,
        title: String,
        description: String,
        amountCents: Long,
        date: String,
        paymentMethod: String = ExpensePaymentMethod.UNKNOWN,
        installmentCount: Int = 1
    ): String? {
        val validation = validateExpense(title, description, amountCents, date, paymentMethod, installmentCount)
        if (validation != null) return validation
        dao.updateExpense(id, categoryId, title.trim(), description.trim(), amountCents, date, paymentMethod, installmentCount)
        return null
    }
    suspend fun deleteExpense(id: String) = dao.softDeleteExpense(id)

    suspend fun saveMonthlyBudget(month: String, categoryId: String?, limitCents: Long): String? {
        if (runCatching { java.time.YearMonth.parse(month) }.isFailure) return "Selecione um mês válido."
        if (limitCents <= 0) return "O limite do orçamento deve ser maior que zero."
        if (categoryId != null && dao.categoryById(categoryId) == null) return "Selecione uma categoria válida."
        val id = "$month|${categoryId ?: "GENERAL"}"
        dao.upsertMonthlyBudget(MonthlyBudgetEntity(id, month, categoryId, limitCents))
        return null
    }

    suspend fun deleteMonthlyBudget(id: String) = dao.deleteMonthlyBudget(id)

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
    ): String? {
        val validation = validateExpense(title, description, amountCents, startDate, paymentMethod, installmentCount)
        if (validation != null) return validation
        if (dao.categoryById(categoryId) == null) return "Selecione uma categoria válida."
        if (frequency !in RecurringSchedule.frequencies) return "Selecione uma frequência válida."
        val start = runCatching { LocalDate.parse(startDate) }.getOrNull()
            ?: return "Informe uma data inicial válida."
        val end = endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (endDate != null && end == null) return "Informe uma data final válida."
        if (end != null && end.isBefore(start)) return "A data final não pode ser anterior à inicial."
        val existing = id?.let { dao.recurringExpenseById(it) }
        if (id != null && existing == null) return "Despesa recorrente não encontrada."
        dao.upsertRecurringExpense(
            RecurringExpenseEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                categoryId = categoryId,
                title = title.trim(),
                description = description.trim(),
                amountCents = amountCents,
                paymentMethod = paymentMethod,
                installmentCount = installmentCount,
                frequency = frequency,
                startDate = start.toString(),
                endDate = end?.toString(),
                nextDate = existing?.nextDate?.takeIf { it >= start.toString() } ?: start.toString(),
                isActive = existing?.isActive ?: true
            )
        )
        return null
    }

    suspend fun generateDueRecurringOccurrences(today: LocalDate = LocalDate.now()) =
        dao.generateDueRecurringOccurrences(today.toString())

    suspend fun confirmRecurringOccurrence(id: String): Boolean = dao.confirmRecurringOccurrence(id)
    suspend fun skipRecurringOccurrence(id: String): Boolean = dao.skipRecurringOccurrence(id)
    suspend fun setRecurringExpenseActive(id: String, active: Boolean) = dao.setRecurringExpenseActive(id, active)
    suspend fun deleteRecurringExpense(id: String) = dao.removeRecurringExpense(id)

    suspend fun addCreditCard(name: String): String? {
        val normalizedName = name.trim()
        if (normalizedName.isBlank() || normalizedName.length > 60) return "O nome do cartão deve ter entre 1 e 60 caracteres."
        if (dao.creditCardNameCount(normalizedName) > 0) return "Já existe um cartão com esse nome."
        dao.upsertCreditCard(CreditCardEntity(UUID.randomUUID().toString(), normalizedName))
        return null
    }

    suspend fun updateCreditCard(id: String, name: String): String? {
        val normalizedName = name.trim()
        if (normalizedName.isBlank() || normalizedName.length > 60) return "O nome do cartão deve ter entre 1 e 60 caracteres."
        if (dao.creditCardNameCount(normalizedName, id) > 0) return "Já existe um cartão com esse nome."
        dao.updateCreditCard(id, normalizedName)
        return null
    }

    suspend fun archiveCreditCard(id: String) = dao.setCreditCardArchived(id, true)
    suspend fun restoreCreditCard(id: String) = dao.setCreditCardArchived(id, false)

    suspend fun addCardPayment(cardId: String, amountCents: Long, paidDate: String): String? {
        if (dao.creditCardById(cardId) == null) return "Selecione um cartão válido."
        if (amountCents <= 0) return "O valor da fatura deve ser maior que zero."
        if (runCatching { LocalDate.parse(paidDate) }.isFailure) return "Informe uma data válida."
        dao.upsertCreditCardPayment(
            CreditCardPaymentEntity(UUID.randomUUID().toString(), cardId, amountCents, paidDate)
        )
        return null
    }

    suspend fun updateCardPayment(id: String, amountCents: Long, paidDate: String): String? {
        if (amountCents <= 0) return "O valor da fatura deve ser maior que zero."
        if (runCatching { LocalDate.parse(paidDate) }.isFailure) return "Informe uma data válida."
        dao.updateCardPayment(id, amountCents, paidDate)
        return null
    }

    private fun validateExpense(
        title: String,
        description: String,
        amountCents: Long,
        date: String,
        paymentMethod: String,
        installmentCount: Int
    ): String? {
        if (amountCents <= 0) return "O valor deve ser maior que zero."
        if (title.isBlank() || title.trim().length > 120) return "O título é obrigatório e deve ter até 120 caracteres."
        if (description.length > 1000) return "A descrição deve ter até 1.000 caracteres."
        if (runCatching { LocalDate.parse(date) }.isFailure) return "Informe uma data válida no formato AAAA-MM-DD."
        if (paymentMethod != ExpensePaymentMethod.UNKNOWN && paymentMethod !in ExpensePaymentMethod.options) {
            return "Selecione uma forma de pagamento válida."
        }
        if (paymentMethod == ExpensePaymentMethod.CREDIT_INSTALLMENTS) {
            if (installmentCount !in 2..36) return "Informe entre 2 e 36 parcelas."
        } else if (installmentCount != 1) {
            return "A quantidade de parcelas só se aplica ao crédito parcelado."
        }
        return null
    }
}
