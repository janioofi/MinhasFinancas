package com.janioofi.minhasfinancas

import com.janioofi.minhasfinancas.data.PostgresDirectClient
import com.janioofi.minhasfinancas.data.PostgresSettings
import com.janioofi.minhasfinancas.data.AndroidTrustSocketFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class PostgresSettingsTest {
    @Test
    fun defaultsUseRailwayPublicEndpointWithoutCredentials() {
        val settings = PostgresSettings()

        assertEquals("ballast.proxy.rlwy.net", settings.host)
        assertEquals("49044", settings.port)
        assertEquals("railway", settings.database)
        assertTrue(settings.username.isEmpty())
        assertTrue(settings.schema.isEmpty())
    }

    @Test
    fun androidTrustSocketFactoryInitializesWithSystemTrustStore() {
        val factory = AndroidTrustSocketFactory()

        assertTrue(factory.defaultCipherSuites.isNotEmpty())
        assertTrue(factory.supportedCipherSuites.isNotEmpty())
    }

    @Test
    fun rejectsSchemaThatDoesNotMatchDatabaseRole() {
        assertThrows(IllegalArgumentException::class.java) {
            PostgresDirectClient(
                PostgresSettings(
                    host = "db.example.com",
                    port = "5432",
                    database = "minhas_financas",
                    username = "janio",
                    schema = "mariana"
                ),
                "secret".toCharArray()
            )
        }
    }

    @Test
    fun rejectsInvalidPortBeforeOpeningConnection() {
        assertThrows(IllegalArgumentException::class.java) {
            PostgresDirectClient(
                PostgresSettings(
                    host = "db.example.com",
                    port = "70000",
                    database = "minhas_financas",
                    username = "janio",
                    schema = "janio"
                ),
                "secret".toCharArray()
            )
        }
    }
}
