package com.salikkhan.portico.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.google.gson.Gson
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Tiny Android Keystore wrapper. Secret values are AES/GCM encrypted before
 * they reach SharedPreferences. If the Keystore cannot provide a key, the app
 * refuses to persist the value rather than falling back to plaintext.
 */
private class SecureStore(context: Context) {
    private val preferences = context.getSharedPreferences("portico.secret", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    fun put(name: String, value: String): Boolean = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val payload = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
        // Synchronous commit: an async apply can be lost when the process is
        // killed right after sign-in, which looks exactly like a lost session.
        preferences.edit().putString(name, payload).commit()
    }.getOrDefault(false)

    fun get(name: String): String? {
        val payload = preferences.getString(name, null) ?: return null
        return runCatching {
            val separator = payload.indexOf(':')
            if (separator <= 0) return null
            val iv = Base64.decode(payload.substring(0, separator), Base64.NO_WRAP)
            val encrypted = Base64.decode(payload.substring(separator + 1), Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrNull()
    }

    fun remove(name: String): Boolean = preferences.edit().remove(name).commit()

    fun clear(): Boolean = preferences.edit().clear().commit()

    private companion object {
        const val ALIAS = "portico.portal.session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

class SessionVault(context: Context) {
    private val secure = SecureStore(context)
    private val gson = Gson()

    fun saveCookies(jar: CookieJar): Boolean {
        val snapshot = CookieJar(
            cookies = jar.cookies.filterNot { it.isExpired() }.toMutableList(),
            syntheticLifetimeSeconds = jar.syntheticLifetimeSeconds,
        )
        return secure.put(COOKIES, gson.toJson(snapshot))
    }

    fun loadCookies(): CookieJar? {
        val json = secure.get(COOKIES) ?: return null
        val loaded = runCatching { gson.fromJson(json, CookieJar::class.java) }.getOrNull() ?: return null
        // Older builds stamped session cookies with a short synthetic expiry.
        // The server decides real validity, so migrate them back to session cookies
        // before pruning anything that has genuinely expired.
        for (index in loaded.cookies.indices) {
            val cookie = loaded.cookies[index]
            if (cookie.isSessionCookie && cookie.expiresAt != null) {
                loaded.cookies[index] = cookie.copy(expiresAt = null)
            }
        }
        loaded.cookies.removeAll { it.isExpired() }
        return loaded
    }

    fun saveCredentials(credentials: StoredCredentials) {
        secure.put(CREDENTIALS, gson.toJson(credentials))
    }

    fun loadCredentials(): StoredCredentials? {
        val json = secure.get(CREDENTIALS) ?: return null
        return runCatching { gson.fromJson(json, StoredCredentials::class.java) }.getOrNull()
    }

    fun deleteCredentials() {
        secure.remove(CREDENTIALS)
    }

    fun deleteAll() {
        secure.clear()
    }

    private companion object {
        const val COOKIES = "portal.cookies"
        const val CREDENTIALS = "portal.credentials"
    }
}

/** On-device cache of read-only portal snapshots. Never cookies, passwords, captcha, or HTML. */
class AppCache(context: Context) {
    private val preferences = context.getSharedPreferences("portico.cache", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun <T> save(key: String, value: T) {
        runCatching {
            preferences.edit { putString(key, gson.toJson(value)) }
        }
    }

    fun <T> load(key: String, type: Class<T>): T? {
        val json = preferences.getString(key, null) ?: return null
        return runCatching { gson.fromJson(json, type) }.getOrNull()
    }

    fun clear(): Boolean = preferences.edit().clear().commit()
}
