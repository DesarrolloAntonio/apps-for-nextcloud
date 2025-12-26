package com.desarrollodroide.nextcloudapps.data.security

/**
 * Platform-agnostic interface for secure credential storage.
 *
 * Android: Uses EncryptedSharedPreferences backed by Android Keystore
 * iOS: Uses KeychainSettings backed by Apple Keychain
 */
interface SecureSettings {
    fun putString(key: String, value: String)
    fun getString(key: String): String?
    fun remove(key: String)
    fun clear()
}

/**
 * Factory to create platform-specific SecureSettings implementation.
 */
expect fun createSecureSettings(): SecureSettings
