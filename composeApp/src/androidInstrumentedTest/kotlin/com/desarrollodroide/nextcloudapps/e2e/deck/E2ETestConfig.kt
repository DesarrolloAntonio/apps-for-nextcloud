package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.platform.app.InstrumentationRegistry
import java.util.Properties

/**
 * Configuration for E2E tests.
 * Reads credentials from the `e2e_credentials.properties` asset that `generateE2eCredentials`
 * (composeApp/build.gradle.kts) writes into the TEST APK from `e2e.properties`. An instrumentation
 * argument with the same key (lowercase) still wins — that is how the LAN URL is overridden.
 *
 * ## The three accounts
 *
 * The app is **single-session** (`AuthRepositoryImpl` stores one `NextcloudAccount` under
 * `nextcloud_session_secure`, with no list or picker), so the owner and the recipient of a shared
 * folder **cannot be on the same device**. The sharing tests pair devices: account [A] on one and
 * [B] on the other.
 *
 *  - [A]: the owner. Creates the folders and shares them. It is the usual one; tests that are not
 *    about sharing only use this one.
 *  - [B]: the recipient. Must see in "Shared with you" whatever A shares with it.
 *  - [C]: an outsider. Nothing is shared with it: it is the negative control. Without it, "B sees
 *    the folder" would pass just the same with a bug that showed it to everybody.
 *
 * [B] and [C] are optional. If they are missing from `e2e.properties`, [hasSharingAccounts] is
 * `false` and the sharing tests must skip (`Assume.assumeTrue(...)`) instead of failing, so the
 * rest of the suite keeps running on a machine with a single configured account.
 */
object E2ETestConfig {

    /** A test account. The password is always an **app password**, never the account's own. */
    data class Account(
        val username: String,
        val appPassword: String
    ) {
        val isConfigured: Boolean get() = username.isNotBlank() && appPassword.isNotBlank()

        /**
         * The same id a real login writes (`AuthRepositoryImpl`: hash of `server_user`). Room does
         * not use it (it derives its own `user@server` key), but the session must look like that of
         * a real user.
         */
        fun accountId(serverUrl: String): String = "${serverUrl}_$username".hashCode().toString()

        /**
         * `NextcloudAccount` JSON to inject into the secure store, field by field like a real login:
         * `displayName` = username (that is what the server returns for the test accounts),
         * `avatarUrl` with the same shape, `isActive` left unwritten (a real login leaves it
         * `false`). The one remaining difference: a real login also stores `email`; no screen
         * draws it.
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

    /**
     * Account **A**: the owner. The usual one.
     *
     * With `-e e2e_as b` (or `c`) another account takes its place in the tests that only need one: the server lets each
     * account make some ten lists an hour, and the suite of Tasks needs more.
     */
    val accountA: Account by lazy {
        when (InstrumentationRegistry.getArguments().getString("e2e_as")) {
            "b" -> accountB
            "c" -> accountC
            else -> Account(getArgument("e2e_username"), getArgument("e2e_app_password"))
        }
    }

    /** Account **B**: the recipient of the shares. */
    val accountB: Account by lazy {
        Account(getArgument("e2e_b_username"), getArgument("e2e_b_app_password"))
    }

    /** Account **C**: negative control, nothing is shared with it. */
    val accountC: Account by lazy {
        Account(getArgument("e2e_c_username"), getArgument("e2e_c_app_password"))
    }

    // Compatibility aliases: the existing suites (Deck, BookmarksTrash) use these.
    val username: String get() = accountA.username
    val appPassword: String get() = accountA.appPassword

    val isConfigured: Boolean by lazy { serverUrl.isNotBlank() && accountA.isConfigured }

    /**
     * `true` when there are at least an owner and a recipient, the minimum to test sharing.
     * Without [accountC] the positive tests can run, but **the negative ones stay uncovered** and
     * that must be noted in the log, not taken as passed.
     */
    val hasSharingAccounts: Boolean by lazy {
        isConfigured && accountB.isConfigured
    }

    /** `true` when there is also a negative control. */
    val hasNegativeControlAccount: Boolean by lazy {
        hasSharingAccounts && accountC.isConfigured
    }

    /**
     * The runner argument if present; otherwise the generated asset (`e2e_username` → `E2E_USERNAME`).
     * Do not pass credentials as arguments: they reach the device as `am instrument -e`, readable on the
     * command line.
     */
    private fun getArgument(key: String): String =
        InstrumentationRegistry.getArguments().getString(key)?.takeIf { it.isNotBlank() }
            ?: generated.getProperty(key.uppercase(), "")

    private const val CREDENTIALS_ASSET = "e2e_credentials.properties"

    /** Empty if the test APK was built without `e2e.properties`: then [isConfigured] is `false`. */
    private val generated: Properties by lazy {
        Properties().apply {
            runCatching {
                InstrumentationRegistry.getInstrumentation().context.assets.open(CREDENTIALS_ASSET).use { load(it) }
            }
        }
    }

    /** Generates the JSON representation of a NextcloudAccount for injection. Defaults to account A. */
    fun generateAccountJson(account: Account = accountA): String = account.toAccountJson(serverUrl)
}
