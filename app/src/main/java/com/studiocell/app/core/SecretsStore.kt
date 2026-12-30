package com.studiocell.app.core

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Segredos (token GitHub, chaves de IA) em EncryptedSharedPreferences (AES-256-GCM).
 * Se o Keystore falhar no aparelho, cai para SharedPreferences privado (nunca para o projeto).
 */
class SecretsStore(context: Context) {

    private val prefs = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "studiocell_secrets_enc",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        context.getSharedPreferences("studiocell_secrets_fallback", Context.MODE_PRIVATE)
    }

    fun get(key: String): String = prefs.getString(key, "") ?: ""

    fun set(key: String, value: String): Boolean = try {
        prefs.edit().putString(key, value).apply()
        true
    } catch (e: Exception) {
        false
    }

    fun delete(key: String): Boolean = try {
        prefs.edit().remove(key).apply()
        true
    } catch (e: Exception) {
        false
    }

    fun has(key: String): Boolean = get(key).isNotEmpty()
}
