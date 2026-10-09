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
     * @param account cuál de las cuentas de test se inyecta. Por defecto la **A** (dueña), que es
     *   lo que quieren todos los tests que no van de compartir. Para los shares se pasa
     *   [E2ETestConfig.accountB] o [E2ETestConfig.accountC] — pero ojo: la app **sólo guarda una
     *   sesión**, así que inyectar B **sustituye** a A en ese device. Dos cuentas a la vez exige
     *   dos devices (ver `docs/testplans/README.md` §6).
     */
    fun injectAuthenticatedSession(
        account: E2ETestConfig.Account = E2ETestConfig.accountA,
        serverUrl: String = E2ETestConfig.serverUrl
    ) {
        require(serverUrl.isNotBlank()) {
            "E2E_SERVER_URL not configured. Check e2e.properties file."
        }
        require(account.isConfigured) {
            "La cuenta de test no está configurada (usuario o app-password vacíos). " +
                "Revisa e2e.properties — para compartir hacen falta E2E_B_* y E2E_C_*."
        }

        val securePrefs = getSecurePreferences()
        val accountJson = account.toAccountJson(serverUrl)

        securePrefs.edit()
            .putString(KEY_SESSION, accountJson)
            .commit() // Use commit() for synchronous write in tests

        syncInMemorySession(account, serverUrl)
    }

    /**
     * Escribir el almacén seguro NO basta en el primer test tras instalar.
     *
     * `AuthRepositoryImpl` lee la sesión **una vez**, en su `init`, y el `Application` —con Koin—
     * arranca en este mismo proceso ANTES que el test. Recién instalada la app no hay nada que leer:
     * su `sessionState` se queda en `null`, `BoardsListViewModel` dice «Session cleared» y la lista
     * de tableros sale vacía («No boards yet») aunque el sync en segundo plano —que lee el almacén
     * cada vez— sí traiga los 7 tableros. En los tests siguientes no pasa porque el proceso nuevo
     * ya encuentra la sesión que dejó el anterior.
     *
     * Era el «Could not find board» del PRIMER test de cada pasada (CardE2ETest, CardAttributes…),
     * medido el 2026-10-09 en logcat. Para un usuario real no ocurre: el login pasa por
     * `saveSession`, que es justo lo que se hace aquí si el repositorio en memoria no la tiene.
     */
    private fun syncInMemorySession(account: E2ETestConfig.Account, serverUrl: String) {
        val repo = runCatching {
            org.koin.core.context.GlobalContext.get()
                .get<com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository>()
        }.getOrNull() ?: return
        val actual = repo.sessionState.value
        if (actual?.username == account.username && actual.serverUrl == serverUrl &&
            actual.appPassword == account.appPassword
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
