package com.janioofi.minhasfinancas.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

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
    val syncState: String = "PENDING"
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
