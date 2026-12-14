package com.desarrollodroide.nextcloudapps.data.security

import co.touchlab.kermit.Logger
import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask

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
     * On iOS the keychain **survives deleting the app**: the data container goes (Room databases
     * included) but the credentials stay, so after reinstalling the app started already logged in,
     * with the session of whoever had it before and no databases. On Android this does not happen
     * —`EncryptedSharedPreferences` lives inside the app data— so the two platforms also behaved
     * differently.
     *
     * `NSUserDefaults` is deleted with the app, so its absence is the signal for "fresh install":
     * the keychain is cleared **only once** and the mark is left.
     *
     * The mark alone is not enough: someone who already has the app installed does not have it
     * either, and updating must not log them out. That is why it also checks whether any Room
     * database is left in `Documents` — if so, this is an update and only the mark is set. Deleting
     * the app removes the databases and `NSUserDefaults` together, so both signals are only missing
     * together on a clean install.
     *
     * The decision itself lives in [KeychainResetPolicy], in `commonMain`, because there are no tests
     * here in `iosMain`. What is below only reads the two signals and acts.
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
        val documents = NSSearchPathForDirectoriesInDomains(
            directory = NSDocumentDirectory,
            domainMask = NSUserDomainMask,
            expandTilde = true
        ).firstOrNull() as? String ?: return false
        val contents = NSFileManager.defaultManager
            .contentsOfDirectoryAtPath(documents, null)
            .orEmpty()
        return contents.any { (it as? String)?.endsWith("_database.db") == true }
    }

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

    private companion object {
        const val INSTALLED_MARK_KEY = "com.desarrollodroide.nextcloudapps.keychain.instalada"
    }
}

actual fun createSecureSettings(): SecureSettings {
    return IOSSecureSettings()
}
