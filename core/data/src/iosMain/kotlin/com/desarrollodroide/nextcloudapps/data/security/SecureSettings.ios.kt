package com.desarrollodroide.nextcloudapps.data.security

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.documentsPath
import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDefaults

/**
 * iOS implementation using Apple Keychain via multiplatform-settings.
 * Data is stored securely in the iOS Keychain with hardware-backed encryption.
 */
@OptIn(ExperimentalSettingsImplementation::class, ExperimentalForeignApi::class)
class IOSSecureSettings : SecureSettings {

    private val logger = Logger.withTag("IOSSecureSettings")
    private val keychainSettings = KeychainSettings(service = "com.desarrollodroide.nextcloudapps.credentials")

    init {
        clearIfFreshInstall()
    }

    /**
     * On iOS the keychain **survives deleting the app**, so a reinstalled app would start already logged
     * in. [KeychainResetPolicy] decides when to clear it, and why it needs these two signals. It lives in
     * `commonMain` because there are no tests here in `iosMain`.
     */
    private fun clearIfFreshInstall() {
        val defaults = NSUserDefaults.standardUserDefaults
        val hasMark = defaults.boolForKey(INSTALLED_MARK_KEY)
        // No early `return` on purpose: `shouldClear` is the only decider, so what is tested is what
        // runs. Reading the directory once per launch is not noticeable.
        if (KeychainResetPolicy.shouldClear(hasMark, previousInstallDataRemains())) {
            try {
                keychainSettings.clear()
                logger.i { "Fresh install: keychain cleared" }
            } catch (e: Exception) {
                logger.e(e) { "Could not clear the keychain on a fresh install" }
            }
        }
        defaults.setBool(true, INSTALLED_MARK_KEY)
    }

    /** Is there any Room database in `Documents`? Then the app was already installed. */
    private fun previousInstallDataRemains(): Boolean {
        val contents = NSFileManager.defaultManager.contentsOfDirectoryAtPath(documentsPath(), null).orEmpty()
        return contents.any { (it as? String)?.endsWith("_database.db") == true }
    }

    override fun putString(key: String, value: String) {
        // A failure here goes up: whoever saves a session has to know that it was not saved.
        keychainSettings.putString(key, value)
    }

    override fun getString(key: String): String? {
        return try {
            keychainSettings.getStringOrNull(key)
        } catch (e: Exception) {
            logger.e(e) { "getString FAILED for key: $key" }
            null
        }
    }

    override fun remove(key: String) {
        keychainSettings.remove(key)
    }

    private companion object {
        const val INSTALLED_MARK_KEY = "com.desarrollodroide.nextcloudapps.keychain.installed"
    }
}

actual fun createSecureSettings(): SecureSettings {
    return IOSSecureSettings()
}
