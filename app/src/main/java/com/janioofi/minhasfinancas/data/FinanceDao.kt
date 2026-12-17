package com.janioofi.minhasfinancas.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceDao {
    @Query("SELECT * FROM categories WHERE isArchived = 0 ORDER BY name") fun activeCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories ORDER BY name") fun allCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories WHERE syncState != 'SYNCED'") suspend fun pendingCategories(): List<CategoryEntity>
    @Query("SELECT * FROM expenses WHERE syncState != 'SYNCED'") suspend fun pendingExpenses(): List<ExpenseEntity>
    @Query("SELECT * FROM categories WHERE id = :id") suspend fun categoryById(id: String): CategoryEntity?
    @Query("SELECT * FROM expenses WHERE id = :id") suspend fun expenseById(id: String): ExpenseEntity?
    @Query("SELECT * FROM credit_cards ORDER BY name") fun allCreditCards(): Flow<List<CreditCardEntity>>
    @Query("SELECT * FROM credit_card_payments ORDER BY paidDate DESC, updatedAt DESC") fun allCardPayments(): Flow<List<CreditCardPaymentEntity>>
    @Query("SELECT * FROM credit_cards WHERE syncState != 'SYNCED'") suspend fun pendingCreditCards(): List<CreditCardEntity>
    @Query("SELECT * FROM credit_card_payments WHERE syncState != 'SYNCED'") suspend fun pendingCardPayments(): List<CreditCardPaymentEntity>
    @Query("SELECT COUNT(*) FROM credit_cards WHERE lower(name) = lower(:name) AND (:excludeId IS NULL OR id != :excludeId)")
    suspend fun creditCardNameCount(name: String, excludeId: String? = null): Int
    @Query("SELECT COUNT(*) FROM categories WHERE lower(name) = lower(:name) AND (:excludeId IS NULL OR id != :excludeId)")
    suspend fun categoryNameCount(name: String, excludeId: String? = null): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCategory(category: CategoryEntity)
    @Query("UPDATE categories SET name = :name, colorHex = :colorHex, iconKey = :iconKey, updatedAt = :now, version = version + 1, syncState = 'PENDING' WHERE id = :id")
    suspend fun updateCategory(id: String, name: String, colorHex: String, iconKey: String, now: Long = System.currentTimeMillis())
    @Query("UPDATE categories SET isArchived = :archived, updatedAt = :now, version = version + 1, syncState = 'PENDING' WHERE id = :id")
    suspend fun setCategoryArchived(id: String, archived: Boolean, now: Long = System.currentTimeMillis())
    @Query("SELECT * FROM expenses WHERE deletedAt IS NULL ORDER BY expenseDate DESC, updatedAt DESC") fun activeExpenses(): Flow<List<ExpenseEntity>>
    @Query("SELECT * FROM expenses") suspend fun allExpensesForSync(): List<ExpenseEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCreditCard(card: CreditCardEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCreditCardPayment(payment: CreditCardPaymentEntity)
    @Query("UPDATE credit_cards SET syncState = 'SYNCED', version = :serverVersion WHERE id = :id AND version = :localVersion")
    suspend fun markCreditCardSynced(id: String, localVersion: Int, serverVersion: Int)
    @Query("UPDATE credit_card_payments SET syncState = 'SYNCED', version = :serverVersion WHERE id = :id AND version = :localVersion")
    suspend fun markCardPaymentSynced(id: String, localVersion: Int, serverVersion: Int)
    @Query("UPDATE credit_cards SET name = :name, updatedAt = :now, version = version + 1, syncState = 'PENDING' WHERE id = :id")
    suspend fun updateCreditCard(id: String, name: String, now: Long = System.currentTimeMillis())
    @Query("UPDATE credit_cards SET isArchived = :archived, updatedAt = :now, version = version + 1, syncState = 'PENDING' WHERE id = :id")
    suspend fun setCreditCardArchived(id: String, archived: Boolean, now: Long = System.currentTimeMillis())
    @Query("UPDATE credit_card_payments SET amountCents = :amountCents, paidDate = :paidDate, updatedAt = :now, version = version + 1, syncState = 'PENDING' WHERE id = :id")
    suspend fun updateCardPayment(id: String, amountCents: Long, paidDate: String, now: Long = System.currentTimeMillis())
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertExpense(expense: ExpenseEntity)
    @Query("UPDATE expenses SET categoryId = :categoryId, title = :title, description = :description, amountCents = :amountCents, expenseDate = :expenseDate, paymentMethod = :paymentMethod, installmentCount = :installmentCount, updatedAt = :now, syncState = 'PENDING', version = version + 1 WHERE id = :id")
    suspend fun updateExpense(id: String, categoryId: String, title: String, description: String, amountCents: Long, expenseDate: String, paymentMethod: String, installmentCount: Int, now: Long = System.currentTimeMillis())
    @Query("UPDATE expenses SET deletedAt = :now, updatedAt = :now, syncState = 'PENDING', version = version + 1 WHERE id = :id")
    suspend fun softDeleteExpense(id: String, now: Long = System.currentTimeMillis())
    @Query("UPDATE categories SET syncState = 'SYNCED' WHERE id IN (:ids)")
    suspend fun markCategoriesSynced(ids: List<String>)
    @Query("UPDATE expenses SET syncState = 'SYNCED' WHERE id IN (:ids)")
    suspend fun markExpensesSynced(ids: List<String>)
    @Query("UPDATE categories SET version = :syncedVersion, syncState = 'SYNCED' WHERE id = :id AND version = :localVersion")
    suspend fun markCategorySynced(id: String, localVersion: Int, syncedVersion: Int)
    @Query("UPDATE expenses SET version = :syncedVersion, syncState = 'SYNCED' WHERE id = :id AND version = :localVersion")
    suspend fun markExpenseSynced(id: String, localVersion: Int, syncedVersion: Int)
    @Transaction
    suspend fun upsertCategoryFromServer(category: CategoryEntity) {
        val local = categoryById(category.id)
        if (local?.syncState == "PENDING" && local.version > category.version) return
        upsertCategory(category.copy(syncState = "SYNCED"))
    }

    @Transaction
    suspend fun upsertExpenseFromServer(expense: ExpenseEntity) {
        val local = expenseById(expense.id)
        if (local?.syncState == "PENDING" && local.version > expense.version) return
        upsertExpense(expense.copy(syncState = "SYNCED"))
    }

    @Transaction
    suspend fun upsertCategoriesFromServer(categories: List<CategoryEntity>) {
        categories.forEach { upsertCategoryFromServer(it) }
    }

    @Transaction
    suspend fun upsertExpensesFromServer(expenses: List<ExpenseEntity>) {
        expenses.forEach { upsertExpenseFromServer(it) }
    }

    @Transaction
    suspend fun upsertCreditCardFromServer(card: CreditCardEntity) {
        val local = creditCardById(card.id)
        if (local?.syncState == "PENDING" && local.version > card.version) return
        upsertCreditCard(card.copy(syncState = "SYNCED"))
    }

    @Transaction
    suspend fun upsertCardPaymentFromServer(payment: CreditCardPaymentEntity) {
        val local = cardPaymentById(payment.id)
        if (local?.syncState == "PENDING" && local.version > payment.version) return
        upsertCreditCardPayment(payment.copy(syncState = "SYNCED"))
    }

    @Query("SELECT * FROM credit_cards WHERE id = :id") suspend fun creditCardById(id: String): CreditCardEntity?
    @Query("SELECT * FROM credit_card_payments WHERE id = :id") suspend fun cardPaymentById(id: String): CreditCardPaymentEntity?

    @Transaction
    suspend fun upsertCreditCardsFromServer(cards: List<CreditCardEntity>) {
        cards.forEach { upsertCreditCardFromServer(it) }
    }

    @Transaction
    suspend fun upsertCardPaymentsFromServer(payments: List<CreditCardPaymentEntity>) {
        payments.forEach { upsertCardPaymentFromServer(it) }
    }
}
