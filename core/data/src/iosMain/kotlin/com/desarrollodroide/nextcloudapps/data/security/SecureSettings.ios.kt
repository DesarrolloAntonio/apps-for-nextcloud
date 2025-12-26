package com.desarrollodroide.nextcloudapps.data.security

import co.touchlab.kermit.Logger
import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings

/**
 * iOS implementation using Apple Keychain via multiplatform-settings.
 * Data is stored securely in the iOS Keychain with hardware-backed encryption.
 */
@OptIn(ExperimentalSettingsImplementation::class)
class IOSSecureSettings : SecureSettings {

    private val logger = Logger.withTag("IOSSecureSettings")
    private val keychainSettings = KeychainSettings(service = "com.desarrollodroide.nextcloudapps.credentials")

    override fun putString(key: String, value: String) {
        logger.d { "putString called - key: $key, value length: ${value.length}" }
        try {
            keychainSettings.putString(key, value)
            logger.d { "putString SUCCESS for key: $key" }
        } catch (e: Exception) {
            logger.e(e) { "putString FAILED for key: $key" }
        }
    }

    override fun getString(key: String): String? {
        logger.d { "getString called - key: $key" }
        return try {
            val result = keychainSettings.getStringOrNull(key)
            logger.d { "getString result for $key: ${if (result != null) "found (length: ${result.length})" else "null"}" }
            result
        } catch (e: Exception) {
            logger.e(e) { "getString FAILED for key: $key" }
            null
        }
    }

    override fun remove(key: String) {
        logger.d { "remove called - key: $key" }
        keychainSettings.remove(key)
    }

    override fun clear() {
        logger.d { "clear called" }
        keychainSettings.clear()
    }
}

actual fun createSecureSettings(): SecureSettings {
    return IOSSecureSettings()
}
