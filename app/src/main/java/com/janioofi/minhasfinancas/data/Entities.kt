package com.janioofi.minhasfinancas.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

object ExpensePaymentMethod {
    const val UNKNOWN = "UNKNOWN"
    const val PIX = "PIX"
    const val DEBIT = "DEBIT"
    const val CREDIT = "CREDIT"
    const val CREDIT_INSTALLMENTS = "CREDIT_INSTALLMENTS"
    const val CASH = "CASH"
    const val BOLETO = "BOLETO"

    val options = listOf(PIX, DEBIT, CREDIT, CREDIT_INSTALLMENTS, CASH, BOLETO)

    fun label(value: String): String = when (value) {
        PIX -> "Pix"
        DEBIT -> "Débito"
        CREDIT -> "Crédito"
        CREDIT_INSTALLMENTS -> "Crédito parcelado"
        CASH -> "Dinheiro"
        BOLETO -> "Boleto"
        else -> "Não informado"
    }
}

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val iconKey: String = "category",
    val colorHex: String,
    val isArchived: Boolean = false,
    val version: Int = 1,
    val updatedAt: Long = System.currentTimeMillis(),
    val syncState: String = "PENDING"
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val title: String,
    val description: String = "",
    val amountCents: Long,
    val expenseDate: String,
    val version: Int = 1,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val syncState: String = "PENDING",
    @ColumnInfo(defaultValue = "'UNKNOWN'") val paymentMethod: String = ExpensePaymentMethod.UNKNOWN,
    @ColumnInfo(defaultValue = "1") val installmentCount: Int = 1,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "credit_cards")
data class CreditCardEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isArchived: Boolean = false,
    val version: Int = 1,
    val updatedAt: Long = System.currentTimeMillis(),
    val syncState: String = "PENDING"
)

@Entity(tableName = "credit_card_payments", indices = [Index(value = ["cardId"])])
data class CreditCardPaymentEntity(
    @PrimaryKey val id: String,
    val cardId: String,
    val amountCents: Long,
    val paidDate: String,
    val version: Int = 1,
    val updatedAt: Long = System.currentTimeMillis(),
    val syncState: String = "PENDING"
)

@Entity(tableName = "monthly_budgets", indices = [Index(value = ["month", "categoryId"], unique = true)])
data class MonthlyBudgetEntity(
    @PrimaryKey val id: String,
    val month: String,
    val categoryId: String?,
    val limitCents: Long,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recurring_expenses")
data class RecurringExpenseEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val title: String,
    val description: String,
    val amountCents: Long,
    val paymentMethod: String,
    val installmentCount: Int,
    val frequency: String,
    val startDate: String,
    val endDate: String?,
    val nextDate: String,
    val isActive: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "recurring_occurrences",
    indices = [Index(value = ["recurrenceId", "occurrenceDate"], unique = true)]
)
data class RecurringOccurrenceEntity(
    @PrimaryKey val id: String,
    val recurrenceId: String,
    val occurrenceDate: String,
    val status: String = "PENDING",
    val expenseId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
