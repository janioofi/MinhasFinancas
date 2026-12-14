package com.janioofi.minhasfinancas.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Types
import java.time.LocalDate
import java.util.Properties

data class SyncSummary(val categories: Int, val expenses: Int)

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
            connection.prepareStatement("SELECT to_regclass('categories'), to_regclass('expenses')").use { statement ->
                statement.executeQuery().use { result ->
                    check(result.next() && result.getString(1) != null && result.getString(2) != null) {
                        "As tabelas não existem no schema. Execute database/bootstrap_roles_and_schemas.sql como administrador."
                    }
                }
            }
            "Conectado com TLS ao banco ${settings.database}, schema ${settings.schema}."
        }
    }

    suspend fun synchronize(dao: FinanceDao): SyncSummary = withContext(Dispatchers.IO) {
        val localCategories = dao.pendingCategories()
        val localExpenses = dao.pendingExpenses()
        val connection = connect()
        try {
            verifyIdentity(connection)
            verifyTls(connection)
            connection.autoCommit = false
            try {
                localCategories.forEach { upsertCategory(connection, it) }
                localExpenses.forEach { upsertExpense(connection, it) }
                connection.commit()
            } catch (error: Throwable) {
                connection.rollback()
                throw error
            } finally {
                connection.autoCommit = true
            }

            localCategories.forEach { dao.markCategorySynced(it.id, it.version) }
            localExpenses.forEach { dao.markExpenseSynced(it.id, it.version) }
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
            SyncSummary(localCategories.size, localExpenses.size)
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

    private fun upsertCategory(connection: Connection, category: CategoryEntity) {
        val sql = """
            INSERT INTO categories (id, name, icon_key, color_hex, is_archived, version, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
            ON CONFLICT (id) DO UPDATE SET
                name = EXCLUDED.name,
                icon_key = EXCLUDED.icon_key,
                color_hex = EXCLUDED.color_hex,
                is_archived = EXCLUDED.is_archived,
                version = EXCLUDED.version,
                updated_at = CURRENT_TIMESTAMP
            WHERE categories.version = EXCLUDED.version - 1 OR (
                categories.version = EXCLUDED.version
                AND categories.name IS NOT DISTINCT FROM EXCLUDED.name
                AND categories.icon_key IS NOT DISTINCT FROM EXCLUDED.icon_key
                AND categories.color_hex IS NOT DISTINCT FROM EXCLUDED.color_hex
                AND categories.is_archived IS NOT DISTINCT FROM EXCLUDED.is_archived
            )
            RETURNING id
        """.trimIndent()
        connection.prepareStatement(sql).use { statement ->
            statement.setObject(1, java.util.UUID.fromString(category.id))
            statement.setString(2, category.name)
            statement.setString(3, category.iconKey)
            statement.setString(4, category.colorHex)
            statement.setBoolean(5, category.isArchived)
            statement.setInt(6, category.version)
            statement.executeQuery().use { result ->
                check(result.next()) { "Conflito de versão na categoria '${category.name}'. Sincronização interrompida sem sobrescrever dados." }
            }
        }
    }

    private fun upsertExpense(connection: Connection, expense: ExpenseEntity) {
        val sql = """
            INSERT INTO expenses (id, category_id, title, description, amount, expense_date, version, updated_at, deleted_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, ?)
            ON CONFLICT (id) DO UPDATE SET
                category_id = EXCLUDED.category_id,
                title = EXCLUDED.title,
                description = EXCLUDED.description,
                amount = EXCLUDED.amount,
                expense_date = EXCLUDED.expense_date,
                version = EXCLUDED.version,
                updated_at = CURRENT_TIMESTAMP,
                deleted_at = EXCLUDED.deleted_at
            WHERE expenses.version = EXCLUDED.version - 1 OR (
                expenses.version = EXCLUDED.version
                AND expenses.category_id IS NOT DISTINCT FROM EXCLUDED.category_id
                AND expenses.title IS NOT DISTINCT FROM EXCLUDED.title
                AND expenses.description IS NOT DISTINCT FROM EXCLUDED.description
                AND expenses.amount IS NOT DISTINCT FROM EXCLUDED.amount
                AND expenses.expense_date IS NOT DISTINCT FROM EXCLUDED.expense_date
                AND expenses.deleted_at IS NOT DISTINCT FROM EXCLUDED.deleted_at
            )
            RETURNING id
        """.trimIndent()
        connection.prepareStatement(sql).use { statement ->
            statement.setObject(1, java.util.UUID.fromString(expense.id))
            statement.setObject(2, java.util.UUID.fromString(expense.categoryId))
            statement.setString(3, expense.title)
            statement.setString(4, expense.description)
            statement.setBigDecimal(5, BigDecimal.valueOf(expense.amountCents, 2))
            statement.setObject(6, LocalDate.parse(expense.expenseDate))
            statement.setInt(7, expense.version)
            if (expense.deletedAt == null) statement.setNull(8, Types.TIMESTAMP)
            else statement.setObject(8, java.time.OffsetDateTime.ofInstant(java.time.Instant.ofEpochMilli(expense.deletedAt), java.time.ZoneOffset.UTC))
            statement.executeQuery().use { result ->
                check(result.next()) { "Conflito de versão no gasto '${expense.title}'. Sincronização interrompida sem sobrescrever dados." }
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
            """SELECT id, category_id, title, description, amount, expense_date, version,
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
                        version = result.getInt(7),
                        updatedAt = result.getLong(8),
                        deletedAt = if (result.getObject(9) == null) null else result.getLong(9),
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
