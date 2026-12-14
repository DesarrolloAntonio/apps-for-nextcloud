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
     *
     * @param account which of the test accounts to inject. Defaults to **A** (the owner), which is
     *   what every test that is not about sharing wants. For shares pass [E2ETestConfig.accountB]
     *   or [E2ETestConfig.accountC], but note that the app **only stores one session**, so
     *   injecting B **replaces** A on that device. Two accounts at once need two devices.
     */
    fun injectAuthenticatedSession(
        account: E2ETestConfig.Account = E2ETestConfig.accountA,
        serverUrl: String = E2ETestConfig.serverUrl
    ) {
        require(serverUrl.isNotBlank()) {
            "E2E_SERVER_URL not configured. Check e2e.properties file."
        }
        require(account.isConfigured) {
            "The test account is not configured (empty username or app password). " +
                "Check e2e.properties; sharing needs E2E_B_* and E2E_C_*."
        }

        val securePrefs = getSecurePreferences()
        val accountJson = account.toAccountJson(serverUrl)

        securePrefs.edit()
            .putString(KEY_SESSION, accountJson)
            .commit() // Use commit() for synchronous write in tests

        syncInMemorySession(account, serverUrl)
    }

    /**
     * Writing the secure store is NOT enough in the first test after installing.
     *
     * `AuthRepositoryImpl` reads the session **once**, in its `init`, and the `Application` (with
     * Koin) starts in this same process BEFORE the test. On a freshly installed app there is
     * nothing to read: its `sessionState` stays `null`, `BoardsListViewModel` says «Session
     * cleared» and the board list comes out empty («No boards yet») even though the background
     * sync, which reads the store every time, does bring all the boards. In later tests this does
     * not happen because the new process already finds the session the previous one left.
     *
     * This was the «Could not find board» of the FIRST test of every run (CardE2ETest,
     * CardAttributes…), seen in logcat. A real user never hits it: login goes through
     * `saveSession`, which is exactly what is done here when the in-memory repository does not
     * have the session.
     */
    private fun syncInMemorySession(account: E2ETestConfig.Account, serverUrl: String) {
        val repo = runCatching {
            org.koin.core.context.GlobalContext.get()
                .get<com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository>()
        }.getOrNull() ?: return
        val current = repo.sessionState.value
        if (current?.username == account.username && current.serverUrl == serverUrl &&
            current.appPassword == account.appPassword
        ) return
        kotlinx.coroutines.runBlocking {
            repo.saveSession(
                com.desarrollodroide.nextcloudapps.model.NextcloudAccount(
                    id = account.accountId(serverUrl),
                    serverUrl = serverUrl,
                    username = account.username,
                    displayName = account.username,
                    appPassword = account.appPassword,
                    avatarUrl = "$serverUrl/index.php/avatar/${account.username}/128"
                )
            )
        }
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
