package com.desarrollodroide.nextcloudapps.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.core.content.edit

/**
 * Android implementation using EncryptedSharedPreferences.
 * Data is encrypted using AES-256 with keys stored in Android Keystore.
 */
class AndroidSecureSettings(context: Context) : SecureSettings {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val sharedPreferences: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "secure_credentials",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    override fun putString(key: String, value: String) {
        sharedPreferences.edit { putString(key, value) }
    }

    override fun getString(key: String): String? {
        return sharedPreferences.getString(key, null)
    }

    override fun remove(key: String) {
        sharedPreferences.edit { remove(key) }
    }

    override fun clear() {
        sharedPreferences.edit { clear() }
    }
}

private var appContext: Context? = null

fun initSecureSettings(context: Context) {
    appContext = context.applicationContext
}

actual fun createSecureSettings(): SecureSettings {
    return AndroidSecureSettings(
        appContext ?: throw IllegalStateException(
            "SecureSettings not initialized. Call initSecureSettings(context) first."
        )
    )
}
