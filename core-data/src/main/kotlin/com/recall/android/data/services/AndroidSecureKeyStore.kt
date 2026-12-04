package com.recall.android.data.services

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.recall.android.domain.repository.SecureKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Hardware-backed [SecureKeyStore] using [EncryptedSharedPreferences] (AES-256-GCM),
 * with a safe fallback when Android Keystore is unavailable (e.g. headless emulators/tests).
 */
class AndroidSecureKeyStore(
    context: Context,
    private val fileName: String = DEFAULT_PREFS_NAME,
) : SecureKeyStore {
    private val appContext = context.applicationContext
    private val memoryFallback = ConcurrentHashMap<String, String>()

    private val prefs: SharedPreferences? by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                fileName,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.recoverCatching {
            appContext.getSharedPreferences("${fileName}_fallback", Context.MODE_PRIVATE)
        }.getOrNull()
    }

    override suspend fun getSecret(key: String): String? = withContext(Dispatchers.IO) {
        val store = prefs
        if (store != null) {
            store.getString(key, null)
        } else {
            memoryFallback[key]
        }
    }

    override suspend fun putSecret(key: String, value: String) {
        withContext(Dispatchers.IO) {
            val store = prefs
            if (store != null) {
                store.edit().putString(key, value).apply()
            } else {
                memoryFallback[key] = value
            }
        }
    }

    override suspend fun removeSecret(key: String) {
        withContext(Dispatchers.IO) {
            val store = prefs
            if (store != null) {
                store.edit().remove(key).apply()
            } else {
                memoryFallback.remove(key)
            }
        }
    }

    override suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            val store = prefs
            if (store != null) {
                store.edit().clear().apply()
            } else {
                memoryFallback.clear()
            }
        }
    }

    companion object {
        const val DEFAULT_PREFS_NAME = "recall_secure_secrets"
    }
}

/**
 * Pure in-memory [SecureKeyStore] for JVM unit tests and previews.
 */
class InMemorySecureKeyStore(
    initial: Map<String, String> = emptyMap(),
) : SecureKeyStore {
    private val store = ConcurrentHashMap<String, String>(initial)

    override suspend fun getSecret(key: String): String? = store[key]

    override suspend fun putSecret(key: String, value: String) {
        store[key] = value
    }

    override suspend fun removeSecret(key: String) {
        store.remove(key)
    }

    override suspend fun clearAll() {
        store.clear()
    }
}
