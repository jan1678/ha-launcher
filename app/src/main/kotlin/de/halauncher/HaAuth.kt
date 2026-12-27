package de.halauncher

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Die Anmeldung auf diesem Gerät: das Refresh-Token, verschlüsselt mit einem Schlüssel aus dem
 * Android-Keystore, und die Adressen, an die es geschickt werden darf.
 */
class HaAuth(context: Context) {
    private val preferences = context.getSharedPreferences("ha", Context.MODE_PRIVATE)

    /**
     * Beim Anmelden bestätigte Adressen. Eine später in der (in Drive liegenden) Konfiguration
     * geänderte Adresse bekommt das Token erst nach erneutem Anmelden.
     */
    val trustedUrls: Set<String> get() = preferences.getStringSet(KEY_URLS, emptySet()).orEmpty()

    fun save(refreshToken: String, urls: Collection<String>) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(refreshToken.toByteArray())
        preferences.edit()
            .putString(KEY_TOKEN, Base64.encodeToString(sealed, Base64.NO_WRAP))
            .putStringSet(KEY_URLS, urls.toSet())
            .apply()
    }

    fun refreshToken(): String? {
        val stored = preferences.getString(KEY_TOKEN, null) ?: return null
        return runCatching {
            val sealed = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_LENGTH))
            String(cipher.doFinal(sealed, IV_LENGTH, sealed.size - IV_LENGTH))
        }.getOrNull()
    }

    fun clear() = preferences.edit().clear().apply()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ALIAS = "ha-refresh"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val KEY_TOKEN = "token"
        const val KEY_URLS = "urls"
    }
}
