package com.desarrollodroide.nextcloudapps.network.api.nextcloud

import com.desarrollodroide.nextcloudapps.model.AppPasswordResponse
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.PollResponse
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
     * Try to get app password directly (works if no 2FA)
     */
    suspend fun getAppPassword(
        serverUrl: String,
        username: String,
        password: String
    ): AppPasswordResponse?
    
    /**
     * Test server connection and verify it's Nextcloud.
     *
     * Prefer [validateServer] in new code — this Boolean entry point loses
     * information about *why* a server isn't reachable.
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
     * enter the polling loop. This catches the `overwrite.cli.url`
     * misconfiguration documented in
     * `docs/SERVER_SETUP_TROUBLESHOOTING.md` — otherwise the app hangs
     * silently polling a hostname it can't resolve.
     *
     * The probe uses HEAD/GET with a short timeout and treats **any response
     * code** (including 4xx / 5xx) as "reachable" — we only care that the
     * TCP+TLS+HTTP layers connect. Mapping is reused from [validateServer].
     */
    suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult

    /**
     * Get user info after login
     */
    suspend fun getUserInfo(
        serverUrl: String,
        username: String,
        appPassword: String
    ): UserInfo?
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
