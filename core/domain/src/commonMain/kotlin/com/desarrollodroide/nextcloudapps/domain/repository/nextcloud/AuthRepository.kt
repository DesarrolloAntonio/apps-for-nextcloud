package com.desarrollodroide.nextcloudapps.domain.repository.nextcloud

import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {

    /**
     * Observable session state. Emits the current account when logged in, null when logged out.
     * ViewModels should observe this to react to login/logout events.
     */
    val sessionState: StateFlow<NextcloudAccount?>

    /**
     * `true` once the server has answered 401 to a request signed with the stored session: the
     * app password was revoked or expired and the user has to sign in again. Back to `false` when
     * a session starts or is cleared.
     */
    val sessionRejected: StateFlow<Boolean>

    /**
     * Exchanges the one-time password of an `nc://onetime-login/` QR for a permanent app password.
     * Returns the new password, or a failure if the code was already used.
     *
     * It is a separate step on purpose: the QR token is **not** valid as a credential for the rest of
     * the API, only for this exchange.
     */
    suspend fun exchangeOneTimePassword(
        serverUrl: String,
        loginName: String,
        oneTimePassword: String
    ): Result<String>

    suspend fun loginDirect(
        serverUrl: String,
        username: String,
        password: String
    ): AuthResult
    
    suspend fun startLoginFlow(serverUrl: String): AuthResult
    
    suspend fun pollLoginFlow(
        pollEndpoint: String,
        token: String
    ): PollResponse?
    
    suspend fun createAccountFromPollResponse(
        pollResponse: PollResponse,
        originalServerUrl: String
    ): NextcloudAccount
    
    suspend fun verifyServer(serverUrl: String): Boolean

    /**
     * Structured pre-OAuth server validation. Prefer this over [verifyServer]
     * for the login UI so it can render tailored error messages per
     * [ServerValidationResult] case.
     */
    suspend fun validateServer(serverUrl: String): ServerValidationResult

    /**
     * Post-`/login/v2` reachability probe on the poll endpoint returned by
     * the server. Guards against the `overwrite.cli.url` misconfiguration
     * (the server builds the poll URL from that setting, not from the host
     * the client used) — otherwise the app can hang silently polling a
     * hostname it cannot resolve.
     */
    suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult

    suspend fun getCurrentSession(): NextcloudAccount?

    /**
     * Snapshot of the signed-in session, for callers that sign their own requests (authenticated
     * images). Synchronous, unlike [getCurrentSession]; `null` when nobody is signed in.
     */
    fun currentSessionInfo(): SessionInfo?
    
    /**
     * Returns `Result` because **saving the session can fail**.
     *
     * It used to be `Unit` and the failure was swallowed in a `catch` that only wrote to the log: if
     * the Keychain or the secure store would not allow writing, the app said "welcome", took you to
     * the main screen... and there was no session at all. Everything after that failed without
     * explanation, and on reopening the app it asked you to sign in again.
     */
    suspend fun saveSession(account: NextcloudAccount): Result<Unit>
    
    suspend fun clearSession()
    
    suspend fun clearPersistedSession()
    
    suspend fun validateSession(): Boolean
    
    suspend fun saveCredentials(credentials: SavedCredentials)
    
    suspend fun getSavedCredentials(): SavedCredentials?
    
    suspend fun clearSavedCredentials()
    
    suspend fun updateRememberCredentialsState(remember: Boolean)
}
