package com.desarrollodroide.nextcloudapps.network.api.nextcloud

import com.desarrollodroide.nextcloudapps.model.AppPasswordResponse
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import kotlinx.serialization.Serializable

interface NextcloudAuthApi {
    /**
     * Start Login Flow v2 for 2FA support
     */
    suspend fun startLoginFlow(serverUrl: String): LoginFlowResponse
    
    /**
     * Poll for login completion
     */
    suspend fun pollLoginFlow(
        pollEndpoint: String,
        token: String
    ): PollResponse?
    
    /**
     * Try to get app password directly (works if no 2FA).
     *
     * Returns a structured [AppPasswordResult] so callers can distinguish a
     * wrong-password 401 from a 2FA / app-password-required 403 — mapping
     * everything to `null` would leave us guessing 2FA every time the user
     * mistypes their password.
     */
    suspend fun getAppPassword(
        serverUrl: String,
        username: String,
        password: String
    ): AppPasswordResult
    
    /**
     * Exchanges the **one-time** password from an `nc://onetime-login/` QR for a real app password.
     *
     * `GET /ocs/v2.php/core/getapppassword-onetime`, with Basic Auth and the QR password.
     * Available since **Nextcloud 33**.
     *
     * This is NOT the same as [getAppPassword]. The QR token is good for **this call only**: the server
     * requires the session to come from a `one_time_token` and returns a new PERMANENT token. With the QR token
     * any other API request is rejected, so it cannot be used directly as an app password.
     *
     * A 403 here means "that code was already used or is not a one-time code", not 2FA.
     */
    suspend fun getAppPasswordFromOneTime(
        serverUrl: String,
        username: String,
        oneTimePassword: String
    ): AppPasswordResult

    /**
     * Test server connection and verify it's Nextcloud.
     *
     * It does not say *why* a server isn't reachable: for that, use [validateServer].
     */
    suspend fun verifyServer(serverUrl: String): Boolean

    /**
     * Structured pre-OAuth server validation.
     *
     * Hits `GET <serverUrl>/status.php` and maps every possible outcome
     * (including network-layer exceptions) to a [ServerValidationResult]
     * case. Callers are expected to render each case with a tailored,
     * user-facing message.
     */
    suspend fun validateServer(serverUrl: String): ServerValidationResult

    /**
     * Best-effort reachability probe for an arbitrary URL.
     *
     * Used after `POST /login/v2` to verify that the `poll.endpoint` URL the
     * server returned is actually reachable from this device *before* we
     * enter the polling loop. This catches a misconfigured `overwrite.cli.url`:
     * the server builds the poll URL from that setting, not from the host the
     * client used — otherwise the app hangs silently polling a hostname it
     * can't resolve.
     *
     * The probe uses HEAD/GET with a short timeout and treats **any response
     * code** (including 4xx / 5xx) as "reachable" — we only care that the
     * TCP+TLS+HTTP layers connect. Mapping is reused from [validateServer].
     */
    suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult

    /**
     * `DELETE /ocs/v2.php/core/apppassword`: the server forgets the app password the request is signed with. Otherwise
     * it would stay in the user's list of devices, and good for signing in, for ever.
     *
     * @return whether it no longer is valid. It throws if the server cannot be reached.
     */
    suspend fun deleteAppPassword(serverUrl: String, username: String, appPassword: String): Boolean

    /**
     * Get user info after login
     */
    suspend fun getUserInfo(
        serverUrl: String,
        username: String,
        appPassword: String
    ): UserInfo?
}

/**
 * Outcome of `GET /ocs/v2.php/core/getapppassword` with Basic Auth.
 *
 * Nextcloud's response codes carry different meanings: collapsed to `null`, a plain wrong password would be
 * shown as "this account requires 2FA". Each branch here lets the repository surface the correct message.
 */
sealed class AppPasswordResult {
    /** 200 OK with an `apppassword` payload. */
    data class Success(val response: AppPasswordResponse) : AppPasswordResult()

    /** 401 Unauthorized — wrong username or password. */
    data object InvalidCredentials : AppPasswordResult()

    /**
     * 403 Forbidden — typically 2FA enabled or the supplied password is
     * already an app password and the server refuses to mint another.
     */
    data object TwoFactorRequired : AppPasswordResult()

    /** Any other failure (network, 5xx, malformed body, etc.). */
    data class Error(
        val statusCode: Int? = null,
        val cause: String? = null
    ) : AppPasswordResult()
}

@Serializable
data class ServerStatus(
    val installed: Boolean = false,
    val maintenance: Boolean = false,
    val needsDbUpgrade: Boolean = false,
    val version: String? = null,
    val versionstring: String? = null,
    val edition: String? = null,
    val productname: String? = null,
    val extendedSupport: Boolean = false
)

@Serializable
data class UserInfo(
    val id: String,
    val displayName: String? = null,
    val email: String? = null
)
