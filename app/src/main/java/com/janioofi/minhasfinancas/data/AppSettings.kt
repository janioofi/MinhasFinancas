package com.janioofi.minhasfinancas.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.settingsStore by preferencesDataStore(name = "app_settings")

data class PostgresSettings(
    val host: String = "ballast.proxy.rlwy.net",
    val port: String = "49044",
    val database: String = "railway",
    val username: String = "",
    val schema: String = ""
)

data class SavedCredentials(val username: String, val password: String)

class AppSettings(private val context: Context) {
    private val usernameKey = stringPreferencesKey("postgres_username")
    private val encryptedCredentialsKey = stringPreferencesKey("postgres_credentials_encrypted")

    suspend fun loadCredentials(): SavedCredentials? {
        val encrypted = context.settingsStore.data.first()[encryptedCredentialsKey] ?: return null
        val parts = encrypted.split('.', limit = 2)
        return try {
            check(parts.size == 2) { "As credenciais salvas estão inválidas." }
            withContext(Dispatchers.IO) {
                val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateCredentialKey(), GCMParameterSpec(128, iv))
                val plaintext = cipher.doFinal(ciphertext).toString(StandardCharsets.UTF_8)
                val separator = plaintext.indexOf('\n')
                check(separator > 0 && separator < plaintext.lastIndex) {
                    "As credenciais salvas estão inválidas. Faça login novamente."
                }
                SavedCredentials(plaintext.substring(0, separator), plaintext.substring(separator + 1))
            }
        } catch (error: Exception) {
            clearCredentials()
            throw IllegalStateException("Não foi possível desbloquear as credenciais salvas. Faça login novamente.", error)
        }
    }

    suspend fun saveCredentials(username: String, password: String) {
        require(username.matches(Regex("[a-z_][a-z0-9_]{0,62}"))) { "Usuário PostgreSQL inválido." }
        require(password.isNotBlank()) { "A senha PostgreSQL não pode ficar vazia." }
        val encrypted = withContext(Dispatchers.IO) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateCredentialKey())
            val plaintext = "$username\n$password".toByteArray(StandardCharsets.UTF_8)
            try {
                Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + "." +
                    Base64.encodeToString(cipher.doFinal(plaintext), Base64.NO_WRAP)
            } finally {
                plaintext.fill(0)
            }
        }
        context.settingsStore.edit { preferences ->
            preferences[usernameKey] = username
            preferences[encryptedCredentialsKey] = encrypted
        }
    }

    suspend fun clearCredentials() {
        context.settingsStore.edit { preferences ->
            preferences.remove(usernameKey)
            preferences.remove(encryptedCredentialsKey)
        }
    }

    private fun getOrCreateCredentialKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(CREDENTIAL_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                CREDENTIAL_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val CREDENTIAL_KEY_ALIAS = "postgres-login-aes-key"
    }
}
