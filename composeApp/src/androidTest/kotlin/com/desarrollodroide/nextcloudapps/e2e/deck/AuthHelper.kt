package com.desarrollodroide.nextcloudapps.e2e.deck

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.test.platform.app.InstrumentationRegistry

/**
 * Helper class to inject authentication state for E2E tests.
 * This bypasses the OAuth login flow by directly writing credentials
 * to the secure storage that the app uses.
 */
object AuthHelper {

    private const val SECURE_PREFS_FILE = "secure_credentials"
    private const val KEY_SESSION = "nextcloud_session_secure"

    private val targetContext: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * Injects an authenticated session directly into the app's secure storage.
     * Call this before launching the app to start in a logged-in state.
     */
    fun injectAuthenticatedSession() {
        require(E2ETestConfig.isConfigured) {
            "E2E test credentials not configured. Check e2e.properties file."
        }

        val securePrefs = getSecurePreferences()
        val accountJson = E2ETestConfig.generateAccountJson()

        securePrefs.edit()
            .putString(KEY_SESSION, accountJson)
            .commit() // Use commit() for synchronous write in tests
    }

    /**
     * Clears any existing session from secure storage.
     * Useful for testing login flows or starting fresh.
     */
    fun clearSession() {
        val securePrefs = getSecurePreferences()
        securePrefs.edit()
            .remove(KEY_SESSION)
            .commit()
    }

    /**
     * Checks if there's an active session in secure storage.
     */
    fun hasActiveSession(): Boolean {
        val securePrefs = getSecurePreferences()
        return securePrefs.getString(KEY_SESSION, null) != null
    }

    private fun getSecurePreferences(): SharedPreferences {
        val masterKey = MasterKey.Builder(targetContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            targetContext,
            SECURE_PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
}
