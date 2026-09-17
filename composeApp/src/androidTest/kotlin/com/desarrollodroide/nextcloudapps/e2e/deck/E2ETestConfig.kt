package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.platform.app.InstrumentationRegistry
import java.util.Properties

/**
 * Configuration for E2E tests.
 * Reads credentials from the `e2e_credentials.properties` asset that `generateE2eCredentials`
 * (composeApp/build.gradle.kts) writes into the TEST APK from `e2e.properties`. An instrumentation
 * argument with the same key (lowercase) still wins — that is how the LAN URL is overridden.
 *
 * ## Las tres cuentas
 *
 * La app es de **una sola sesión** (`AuthRepositoryImpl` guarda una `NextcloudAccount` bajo
 * `nextcloud_session_secure`, sin lista ni selector), así que dueño y destinatario de una carpeta
 * compartida **no caben en el mismo device**. Los tests de shares emparejan devices: la cuenta [A]
 * en uno y la [B] en otro.
 *
 *  - [A] — dueña. Crea las carpetas y las comparte. Es la de siempre; los tests que no van de
 *    compartir usan sólo ésta.
 *  - [B] — destinataria. Tiene que ver en «Shared with you» lo que A le comparta.
 *  - [C] — ajena. **No** se le comparte nada: es el control negativo. Sin ella, «B ve la carpeta»
 *    pasaría exactamente igual con un bug que se la enseñara a todo el mundo.
 *
 * [B] y [C] son opcionales. Si faltan en `e2e.properties`, [hasSharingAccounts] es `false` y los
 * tests de compartir deben saltarse (`Assume.assumeTrue(...)`) en vez de fallar, para que el resto
 * de la suite siga corriendo en una máquina con una sola cuenta configurada.
 *
 * Plan de test: `docs/testplans/README.md` §6.
 */
object E2ETestConfig {

    /** Una cuenta de test. La contraseña es siempre un **app-password**, nunca la de la cuenta. */
    data class Account(
        val username: String,
        val appPassword: String
    ) {
        val isConfigured: Boolean get() = username.isNotBlank() && appPassword.isNotBlank()

        /**
         * El mismo id que escribe un login real (`AuthRepositoryImpl`: hash de `servidor_usuario`).
         * Antes era `usuario@servidor`, que ningún usuario tiene (qa-campaign R11). Room no lo usa —
         * deriva su propia clave `usuario@servidor` —, pero la sesión debe ser la de un usuario real.
         */
        fun accountId(serverUrl: String): String = "${serverUrl}_$username".hashCode().toString()

        /**
         * JSON de `NextcloudAccount` para inyectar en el almacén seguro, campo a campo como el de un
         * login real: `displayName` = usuario (así lo devuelve el servidor para las cuentas de test),
         * `avatarUrl` con la misma forma, `isActive` sin escribir (un login real lo deja en `false`).
         * Diferencia que queda: el login real guarda también `email`; ninguna pantalla lo pinta.
         */
        fun toAccountJson(serverUrl: String): String = """
            {
                "id": "${accountId(serverUrl)}",
                "serverUrl": "$serverUrl",
                "username": "$username",
                "displayName": "$username",
                "appPassword": "$appPassword",
                "avatarUrl": "$serverUrl/index.php/avatar/$username/128"
            }
        """.trimIndent()
    }

    val serverUrl: String by lazy { getArgument("e2e_server_url") }

    /** Cuenta **A** — dueña. La de siempre. */
    val accountA: Account by lazy {
        Account(getArgument("e2e_username"), getArgument("e2e_app_password"))
    }

    /** Cuenta **B** — destinataria de los shares. */
    val accountB: Account by lazy {
        Account(getArgument("e2e_b_username"), getArgument("e2e_b_app_password"))
    }

    /** Cuenta **C** — control negativo: no se le comparte nada. */
    val accountC: Account by lazy {
        Account(getArgument("e2e_c_username"), getArgument("e2e_c_app_password"))
    }

    // Alias de compatibilidad: las suites existentes (Deck, BookmarksTrash) usan estos.
    val username: String get() = accountA.username
    val appPassword: String get() = accountA.appPassword

    val isConfigured: Boolean by lazy { serverUrl.isNotBlank() && accountA.isConfigured }

    /**
     * `true` cuando hay al menos dueña + destinataria, que es el mínimo para probar compartir.
     * Sin [accountC] se pueden hacer los positivos, pero **los negativos quedan sin cubrir** y hay
     * que anotarlo en el log — no darlos por buenos.
     */
    val hasSharingAccounts: Boolean by lazy {
        isConfigured && accountB.isConfigured
    }

    /** `true` cuando además hay control negativo. */
    val hasNegativeControlAccount: Boolean by lazy {
        hasSharingAccounts && accountC.isConfigured
    }

    /**
     * El argumento del runner si viene; si no, el asset generado (`e2e_username` → `E2E_USERNAME`).
     * Las credenciales ya no viajan como argumentos: llegarían al device como `am instrument -e`,
     * legibles en la línea de órdenes.
     */
    private fun getArgument(key: String): String =
        InstrumentationRegistry.getArguments().getString(key)?.takeIf { it.isNotBlank() }
            ?: generated.getProperty(key.uppercase(), "")

    private const val CREDENTIALS_ASSET = "e2e_credentials.properties"

    /** Vacío si el APK de test se construyó sin `e2e.properties`: entonces [isConfigured] es `false`. */
    private val generated: Properties by lazy {
        Properties().apply {
            runCatching {
                InstrumentationRegistry.getInstrumentation().context.assets.open(CREDENTIALS_ASSET).use { load(it) }
            }
        }
    }

    /**
     * Generates the JSON representation of a NextcloudAccount for injection.
     * Por defecto la cuenta A, que es lo que asumían las suites anteriores.
     */
    fun generateAccountJson(account: Account = accountA): String = account.toAccountJson(serverUrl)
}
