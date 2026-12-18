package com.janioofi.minhasfinancas.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Types
import java.time.LocalDate
import java.util.Properties

data class SyncSummary(val categories: Int, val expenses: Int, val creditCards: Int = 0, val cardPayments: Int = 0)
private data class SyncedVersion(val localVersion: Int, val serverVersion: Int)

class PostgresDirectClient(private val settings: PostgresSettings, private val password: CharArray) {
    private val pullBatchSize = 250

    init {
        require(settings.host.isNotBlank()) { "Informe o host do PostgreSQL." }
        require(settings.database.matches(Regex("[A-Za-z0-9_]{1,63}"))) { "Nome do banco inválido." }
        require(settings.username.matches(Regex("[a-z_][a-z0-9_]{0,62}"))) { "Usuário inválido." }
        require(settings.schema == settings.username) { "O schema deve corresponder ao usuário PostgreSQL." }
        require(settings.port.toIntOrNull() in 1..65535) { "Porta PostgreSQL inválida." }
        require(password.isNotEmpty()) { "Informe a senha do usuário PostgreSQL." }
    }

    suspend fun testConnection(): String = withContext(Dispatchers.IO) {
        connect().use { connection ->
            verifyIdentity(connection)
            verifyTls(connection)
            connection.prepareStatement("SELECT to_regclass('categories'), to_regclass('expenses'), to_regclass('credit_cards'), to_regclass('credit_card_payments')").use { statement ->
                statement.executeQuery().use { result ->
                    check(result.next() && result.getString(1) != null && result.getString(2) != null) {
                        "As tabelas não existem no schema. Execute database/bootstrap_roles_and_schemas.sql como administrador."
                    }
                    check(result.getString(3) != null && result.getString(4) != null) {
                        "As tabelas de cartões não existem. Execute database/migrations/002_credit_cards.sql no schema desta conta."
                    }
                }
            }
            "Conectado com TLS ao banco ${settings.database}, schema ${settings.schema}."
        }
    }

    suspend fun synchronize(dao: FinanceDao): SyncSummary = withContext(Dispatchers.IO) {
        val localCategories = dao.pendingCategories()
        val localExpenses = dao.pendingExpenses()
        val localCards = dao.pendingCreditCards()
        val localCardPayments = dao.pendingCardPayments()
        val connection = connect()
        try {
            verifyIdentity(connection)
            verifyTls(connection)
            verifyCreditCardTables(connection)
            connection.autoCommit = false
            val syncedCategories: Map<String, SyncedVersion>
            val syncedExpenses: Map<String, SyncedVersion>
            val syncedCards: Map<String, SyncedVersion>
            val syncedCardPayments: Map<String, SyncedVersion>
            try {
                syncedCategories = localCategories.associate { category ->
                    category.id to SyncedVersion(category.version, upsertCategory(connection, category))
                }
                syncedCards = localCards.associate { card ->
                    card.id to SyncedVersion(card.version, upsertCreditCard(connection, card))
                }
                syncedExpenses = localExpenses.associate { expense ->
                    expense.id to SyncedVersion(expense.version, upsertExpense(connection, expense))
                }
                syncedCardPayments = localCardPayments.associate { payment ->
                    payment.id to SyncedVersion(payment.version, upsertCardPayment(connection, payment))
                }
                connection.commit()
            } catch (error: Throwable) {
                connection.rollback()
                throw error
            } finally {
                connection.autoCommit = true
            }

            syncedCategories.forEach { (id, versions) ->
                dao.markCategorySynced(id, versions.localVersion, versions.serverVersion)
            }
            syncedExpenses.forEach { (id, versions) ->
                dao.markExpenseSynced(id, versions.localVersion, versions.serverVersion)
            }
            syncedCards.forEach { (id, versions) ->
                dao.markCreditCardSynced(id, versions.localVersion, versions.serverVersion)
            }
            syncedCardPayments.forEach { (id, versions) ->
                dao.markCardPaymentSynced(id, versions.localVersion, versions.serverVersion)
            }
            var afterCategoryId: String? = null
            while (true) {
                val batch = loadCategories(connection, afterCategoryId)
                if (batch.isEmpty()) break
                dao.upsertCategoriesFromServer(batch)
                afterCategoryId = batch.last().id
                if (batch.size < pullBatchSize) break
            }

            var afterExpenseId: String? = null
            while (true) {
                val batch = loadExpenses(connection, afterExpenseId)
                if (batch.isEmpty()) break
                dao.upsertExpensesFromServer(batch)
                afterExpenseId = batch.last().id
                if (batch.size < pullBatchSize) break
            }
            var afterCardId: String? = null
            while (true) {
                val batch = loadCreditCards(connection, afterCardId)
                if (batch.isEmpty()) break
                dao.upsertCreditCardsFromServer(batch)
                afterCardId = batch.last().id
                if (batch.size < pullBatchSize) break
            }
            var afterPaymentId: String? = null
            while (true) {
                val batch = loadCardPayments(connection, afterPaymentId)
                if (batch.isEmpty()) break
                dao.upsertCardPaymentsFromServer(batch)
                afterPaymentId = batch.last().id
                if (batch.size < pullBatchSize) break
            }
            SyncSummary(localCategories.size, localExpenses.size, localCards.size, localCardPayments.size)
        } finally {
            connection.close()
        }
    }

    private fun connect(): Connection {
        val url = "jdbc:postgresql://${settings.host}:${settings.port}/${settings.database}?sslmode=verify-full&connectTimeout=10&socketTimeout=30"
        val properties = Properties().apply {
            setProperty("user", settings.username)
            setProperty("password", String(password))
            setProperty("ApplicationName", "Meu Financeiro Android")
            setProperty("sslfactory", AndroidTrustSocketFactory::class.java.name)
        }
        val connection = DriverManager.getConnection(url, properties)
        try {
            connection.createStatement().use { statement ->
                statement.execute("SET search_path TO ${quoteIdentifier(settings.schema)}, pg_catalog")
            }
            verifyIdentity(connection)
            return connection
        } catch (error: Throwable) {
            connection.close()
            throw error
        }
    }

    private fun verifyIdentity(connection: Connection) {
        connection.prepareStatement("SELECT current_database(), current_user, current_schema()").use { statement ->
            statement.executeQuery().use { result ->
                check(result.next()) { "Não foi possível verificar a conexão." }
                check(result.getString(1) == settings.database) { "O servidor conectou a outro banco de dados." }
                check(result.getString(2) == settings.username) { "O servidor autenticou um usuário diferente do configurado." }
                check(result.getString(3) == settings.schema) { "O schema ativo não corresponde ao usuário configurado." }
            }
        }
    }

    private fun verifyTls(connection: Connection) {
        connection.prepareStatement("SELECT ssl FROM pg_stat_ssl WHERE pid = pg_backend_pid()").use { statement ->
            statement.executeQuery().use { result ->
                check(result.next() && result.getBoolean(1)) { "A conexão não está protegida por TLS." }
            }
        }
    }

    private fun verifyCreditCardTables(connection: Connection) {
        connection.prepareStatement("SELECT to_regclass('credit_cards'), to_regclass('credit_card_payments')").use { statement ->
            statement.executeQuery().use { result ->
                check(result.next() && result.getString(1) != null && result.getString(2) != null) {
                    "As tabelas de cartões não existem. Execute database/migrations/002_credit_cards.sql no schema desta conta."
                }
            }
        }
    }

    private fun upsertCategory(connection: Connection, category: CategoryEntity): Int {
        val sql = """
            INSERT INTO categories (id, name, icon_key, color_hex, is_archived, version, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
            ON CONFLICT (id) DO UPDATE SET
                name = EXCLUDED.name,
                icon_key = EXCLUDED.icon_key,
                color_hex = EXCLUDED.color_hex,
                is_archived = EXCLUDED.is_archived,
                version = CASE
                    WHEN categories.version < EXCLUDED.version THEN categories.version + 1
                    ELSE categories.version
                END,
                updated_at = CURRENT_TIMESTAMP
            WHERE categories.version < EXCLUDED.version OR (
                categories.version = EXCLUDED.version
                AND categories.name IS NOT DISTINCT FROM EXCLUDED.name
                AND categories.icon_key IS NOT DISTINCT FROM EXCLUDED.icon_key
                AND categories.color_hex IS NOT DISTINCT FROM EXCLUDED.color_hex
                AND categories.is_archived IS NOT DISTINCT FROM EXCLUDED.is_archived
            )
            RETURNING version
        """.trimIndent()
        return connection.prepareStatement(sql).use { statement ->
            statement.setObject(1, java.util.UUID.fromString(category.id))
            statement.setString(2, category.name)
            statement.setString(3, category.iconKey)
            statement.setString(4, category.colorHex)
            statement.setBoolean(5, category.isArchived)
            statement.setInt(6, category.version)
            statement.executeQuery().use { result ->
                check(result.next()) { "Conflito de versão na categoria '${category.name}'. Sincronização interrompida sem sobrescrever dados." }
                result.getInt(1)
            }
        }
    }

    private fun upsertExpense(connection: Connection, expense: ExpenseEntity): Int {
        val sql = """
            INSERT INTO expenses (id, category_id, title, description, amount, expense_date, payment_method, installment_count, version, created_at, updated_at, deleted_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, to_timestamp(? / 1000.0), CURRENT_TIMESTAMP, ?)
            ON CONFLICT (id) DO UPDATE SET
                category_id = EXCLUDED.category_id,
                title = EXCLUDED.title,
                description = EXCLUDED.description,
                amount = EXCLUDED.amount,
                expense_date = EXCLUDED.expense_date,
                payment_method = EXCLUDED.payment_method,
                installment_count = EXCLUDED.installment_count,
                version = CASE
                    WHEN expenses.version < EXCLUDED.version THEN expenses.version + 1
                    ELSE expenses.version
                END,
                updated_at = CURRENT_TIMESTAMP,
                deleted_at = EXCLUDED.deleted_at
            WHERE expenses.version < EXCLUDED.version OR (
                expenses.version = EXCLUDED.version
                AND expenses.category_id IS NOT DISTINCT FROM EXCLUDED.category_id
                AND expenses.title IS NOT DISTINCT FROM EXCLUDED.title
                AND expenses.description IS NOT DISTINCT FROM EXCLUDED.description
                AND expenses.amount IS NOT DISTINCT FROM EXCLUDED.amount
                AND expenses.expense_date IS NOT DISTINCT FROM EXCLUDED.expense_date
                AND expenses.payment_method IS NOT DISTINCT FROM EXCLUDED.payment_method
                AND expenses.installment_count IS NOT DISTINCT FROM EXCLUDED.installment_count
                AND expenses.deleted_at IS NOT DISTINCT FROM EXCLUDED.deleted_at
            )
            RETURNING version
        """.trimIndent()
        return connection.prepareStatement(sql).use { statement ->
            statement.setObject(1, java.util.UUID.fromString(expense.id))
            statement.setObject(2, java.util.UUID.fromString(expense.categoryId))
            statement.setString(3, expense.title)
            statement.setString(4, expense.description)
            statement.setBigDecimal(5, BigDecimal.valueOf(expense.amountCents, 2))
            statement.setObject(6, LocalDate.parse(expense.expenseDate))
            statement.setString(7, expense.paymentMethod)
            statement.setInt(8, expense.installmentCount)
            statement.setInt(9, expense.version)
            statement.setLong(10, expense.createdAt)
            if (expense.deletedAt == null) statement.setNull(11, Types.TIMESTAMP)
            else statement.setObject(11, java.time.OffsetDateTime.ofInstant(java.time.Instant.ofEpochMilli(expense.deletedAt), java.time.ZoneOffset.UTC))
            statement.executeQuery().use { result ->
                check(result.next()) { "Conflito de versão no gasto '${expense.title}'. Sincronização interrompida sem sobrescrever dados." }
                result.getInt(1)
            }
        }
    }

            private fun upsertCreditCard(connection: Connection, card: CreditCardEntity): Int {
                val sql = """
                    INSERT INTO credit_cards (id, name, is_archived, version, updated_at)
                    VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)
                    ON CONFLICT (id) DO UPDATE SET
                        name = EXCLUDED.name,
                        is_archived = EXCLUDED.is_archived,
                        version = CASE WHEN credit_cards.version < EXCLUDED.version
                            THEN credit_cards.version + 1 ELSE credit_cards.version END,
                        updated_at = CURRENT_TIMESTAMP
                    WHERE credit_cards.version < EXCLUDED.version OR (
                        credit_cards.version = EXCLUDED.version
                        AND credit_cards.name IS NOT DISTINCT FROM EXCLUDED.name
                        AND credit_cards.is_archived IS NOT DISTINCT FROM EXCLUDED.is_archived
                    )
                    RETURNING version
                """.trimIndent()
                return connection.prepareStatement(sql).use { statement ->
                    statement.setObject(1, java.util.UUID.fromString(card.id))
                    statement.setString(2, card.name)
                    statement.setBoolean(3, card.isArchived)
                    statement.setInt(4, card.version)
                    statement.executeQuery().use { result ->
                        check(result.next()) { "Conflito de versão no cartão '${card.name}'. Sincronização interrompida sem sobrescrever dados." }
                        result.getInt(1)
                    }
                }
            }

            private fun upsertCardPayment(connection: Connection, payment: CreditCardPaymentEntity): Int {
                val sql = """
                    INSERT INTO credit_card_payments (id, card_id, amount, paid_date, version, updated_at)
                    VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                    ON CONFLICT (id) DO UPDATE SET
                        card_id = EXCLUDED.card_id,
                        amount = EXCLUDED.amount,
                        paid_date = EXCLUDED.paid_date,
                        version = CASE WHEN credit_card_payments.version < EXCLUDED.version
                            THEN credit_card_payments.version + 1 ELSE credit_card_payments.version END,
                        updated_at = CURRENT_TIMESTAMP
                    WHERE credit_card_payments.version < EXCLUDED.version OR (
                        credit_card_payments.version = EXCLUDED.version
                        AND credit_card_payments.card_id IS NOT DISTINCT FROM EXCLUDED.card_id
                        AND credit_card_payments.amount IS NOT DISTINCT FROM EXCLUDED.amount
                        AND credit_card_payments.paid_date IS NOT DISTINCT FROM EXCLUDED.paid_date
                    )
                    RETURNING version
                """.trimIndent()
                return connection.prepareStatement(sql).use { statement ->
                    statement.setObject(1, java.util.UUID.fromString(payment.id))
                    statement.setObject(2, java.util.UUID.fromString(payment.cardId))
                    statement.setBigDecimal(3, BigDecimal.valueOf(payment.amountCents, 2))
                    statement.setObject(4, LocalDate.parse(payment.paidDate))
                    statement.setInt(5, payment.version)
                    statement.executeQuery().use { result ->
                        check(result.next()) { "Conflito de versão em uma fatura paga. Sincronização interrompida sem sobrescrever dados." }
                        result.getInt(1)
                    }
                }
            }

            private fun loadCreditCards(connection: Connection, afterId: String?): List<CreditCardEntity> =
                connection.prepareStatement(
                    """SELECT id, name, is_archived, version, (extract(epoch from updated_at) * 1000)::bigint
                        FROM credit_cards WHERE (?::uuid IS NULL OR id > ?::uuid)
                        ORDER BY id LIMIT ?"""
                ).use { statement ->
                    statement.setObject(1, afterId?.let(java.util.UUID::fromString))
                    statement.setObject(2, afterId?.let(java.util.UUID::fromString))
                    statement.setInt(3, pullBatchSize)
                    statement.executeQuery().use { result ->
                        buildList {
                            while (result.next()) add(
                                CreditCardEntity(
                                    id = result.getObject(1).toString(),
                                    name = result.getString(2),
                                    isArchived = result.getBoolean(3),
                                    version = result.getInt(4),
                                    updatedAt = result.getLong(5),
                                    syncState = "SYNCED"
                                )
                            )
                        }
                    }
                }

            private fun loadCardPayments(connection: Connection, afterId: String?): List<CreditCardPaymentEntity> =
                connection.prepareStatement(
                    """SELECT id, card_id, amount, paid_date, version,
                        (extract(epoch from updated_at) * 1000)::bigint
                        FROM credit_card_payments
                        WHERE (?::uuid IS NULL OR id > ?::uuid)
                        ORDER BY id LIMIT ?"""
                ).use { statement ->
                    statement.setObject(1, afterId?.let(java.util.UUID::fromString))
                    statement.setObject(2, afterId?.let(java.util.UUID::fromString))
                    statement.setInt(3, pullBatchSize)
                    statement.executeQuery().use { result ->
                        buildList {
                            while (result.next()) add(
                                CreditCardPaymentEntity(
                                    id = result.getObject(1).toString(),
                                    cardId = result.getObject(2).toString(),
                                    amountCents = result.getBigDecimal(3).movePointRight(2).longValueExact(),
                                    paidDate = LocalDate.parse(result.getString(4)).toString(),
                                    version = result.getInt(5),
                                    updatedAt = result.getLong(6),
                                    syncState = "SYNCED"
                                )
                            )
                        }
                    }
                }
    private fun loadCategories(connection: Connection, afterId: String?): List<CategoryEntity> {
        val categories = mutableListOf<CategoryEntity>()
        connection.prepareStatement(
            """SELECT id, name, icon_key, color_hex, is_archived, version,
                (extract(epoch from updated_at) * 1000)::bigint
                FROM categories
                WHERE (?::uuid IS NULL OR id > ?::uuid)
                ORDER BY id
                LIMIT ?"""
        ).use { statement ->
            statement.setObject(1, afterId?.let(java.util.UUID::fromString))
            statement.setObject(2, afterId?.let(java.util.UUID::fromString))
            statement.setInt(3, pullBatchSize)
            statement.executeQuery().use { result ->
                while (result.next()) {
                    categories += CategoryEntity(
                        id = result.getObject(1).toString(),
                        name = result.getString(2),
                        iconKey = result.getString(3),
                        colorHex = result.getString(4),
                        isArchived = result.getBoolean(5),
                        version = result.getInt(6),
                        updatedAt = result.getLong(7),
                        syncState = "SYNCED"
                    )
                }
            }
        }
        return categories
    }

    private fun loadExpenses(connection: Connection, afterId: String?): List<ExpenseEntity> {
        val expenses = mutableListOf<ExpenseEntity>()
        connection.prepareStatement(
            """SELECT id, category_id, title, description, amount, expense_date, payment_method, installment_count, version,
                (extract(epoch from created_at) * 1000)::bigint,
                (extract(epoch from updated_at) * 1000)::bigint,
                (extract(epoch from deleted_at) * 1000)::bigint
                FROM expenses
                WHERE (?::uuid IS NULL OR id > ?::uuid)
                ORDER BY id
                LIMIT ?"""
        ).use { statement ->
            statement.setObject(1, afterId?.let(java.util.UUID::fromString))
            statement.setObject(2, afterId?.let(java.util.UUID::fromString))
            statement.setInt(3, pullBatchSize)
            statement.executeQuery().use { result ->
                while (result.next()) {
                    expenses += ExpenseEntity(
                        id = result.getObject(1).toString(),
                        categoryId = result.getObject(2).toString(),
                        title = result.getString(3),
                        description = result.getString(4).orEmpty(),
                        amountCents = result.getBigDecimal(5).movePointRight(2).longValueExact(),
                        expenseDate = LocalDate.parse(result.getString(6)).toString(),
                        paymentMethod = result.getString(7),
                        installmentCount = result.getInt(8),
                        version = result.getInt(9),
                        createdAt = result.getLong(10),
                        updatedAt = result.getLong(11),
                        deletedAt = if (result.getObject(12) == null) null else result.getLong(12),
                        syncState = "SYNCED"
                    )
                }
            }
        }
        return expenses
    }

    private fun quoteIdentifier(identifier: String): String {
        require(identifier.matches(Regex("[a-z_][a-z0-9_]{0,62}"))) { "Nome de schema inválido." }
        return "\"$identifier\""
    }
}
