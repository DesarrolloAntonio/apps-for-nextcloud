package com.desarrollodroide.nextcloudapps.data.security

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.documentsPath
import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.convert
import kotlinx.cinterop.ptr
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDefaults
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlock
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword

/**
 * iOS implementation using Apple Keychain via multiplatform-settings.
 * Data is stored securely in the iOS Keychain with hardware-backed encryption.
 */
@OptIn(ExperimentalSettingsImplementation::class, ExperimentalForeignApi::class)
class IOSSecureSettings : SecureSettings {

    private val logger = Logger.withTag("IOSSecureSettings")
    private val keychainSettings = KeychainSettings(service = SERVICE)

    init {
        clearIfFreshInstall()
        allowReadingWhileLocked()
    }

    /**
     * By default the keychain can only be read with the phone unlocked, and iOS starts the app in the background with it
     * locked in a pocket, to upload what is pending: it would find no session. Like this, unlocking once since the
     * phone was turned on is enough.
     *
     * It is changed afterwards, and not given to [KeychainSettings], because there it would be one more condition of
     * every search: what is already stored would not be found, and the user would have to sign in again.
     */
    private fun allowReadingWhileLocked() {
        val service = CFBridgingRetain(SERVICE)
        val items = cfDictionary(kSecClass to kSecClassGenericPassword, kSecAttrService to service)
        val change = cfDictionary(kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlock)
        val status = SecItemUpdate(items, change)
        if (status != errSecSuccess && status != errSecItemNotFound) {
            logger.w { "The keychain can only be read with the phone unlocked ($status)" }
        }
        CFRelease(change)
        CFRelease(items)
        CFBridgingRelease(service)
    }

    private fun cfDictionary(vararg entries: Pair<CFStringRef?, CFTypeRef?>): CFDictionaryRef? =
        CFDictionaryCreateMutable(
            null, entries.size.convert(), kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr
        ).also { dictionary -> entries.forEach { (key, value) -> CFDictionaryAddValue(dictionary, key, value) } }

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
        // A failure here goes up: whoever saves a session has to know that it is not saved.
        keychainSettings.putString(key, value)
        allowReadingWhileLocked()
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
        const val SERVICE = "com.desarrollodroide.nextcloudapps.credentials"
        const val INSTALLED_MARK_KEY = "com.desarrollodroide.nextcloudapps.keychain.installed"
    }
}

actual fun createSecureSettings(): SecureSettings {
    return IOSSecureSettings()
}
