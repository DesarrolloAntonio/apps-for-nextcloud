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
    
    /** @param ownsAppPassword see [NextcloudAccount.ownsAppPassword]. */
    suspend fun createAccountFromPollResponse(
        pollResponse: PollResponse,
        originalServerUrl: String,
        ownsAppPassword: Boolean
    ): NextcloudAccount

    /**
     * Structured pre-OAuth server validation. It is more than a yes or no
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
     * The Keychain or the secure store may not allow writing. If that went unnoticed, the app would open
     * the main screen with no session: everything after it would fail without explanation, and on the next
     * launch it would ask to sign in again.
     */
    suspend fun saveSession(account: NextcloudAccount): Result<Unit>
    
    suspend fun clearSession()

    /**
     * Deletes the app password of [account] from the server, if it was created for this app. It never fails: without a
     * connection the user can sign out all the same.
     */
    suspend fun revokeAppPassword(account: NextcloudAccount)
    
    /**
     * Whether the databases on the device belong to another account than [account]. They can outlive a session
     * (see `SessionUseCase.signInAgain`), and not all of them keep whose each row is.
     */
    suspend fun isLocalDataFromAnotherAccount(account: NextcloudAccount): Boolean

    /** Whose the data on the device is, or `null` if it is not known. It comes without its password. */
    suspend fun localDataOwner(): NextcloudAccount?

    /** `null` when there is nobody's data left. */
    suspend fun setLocalDataOwner(account: NextcloudAccount?)

    /** Whether the server accepts the credentials of [account]. If it cannot be reached, they count as good. */
    suspend fun isAccepted(account: NextcloudAccount): Boolean

    /** [isAccepted] for the stored session. */
    suspend fun validateSession(): Boolean
    
    suspend fun saveCredentials(credentials: SavedCredentials)
    
    suspend fun getSavedCredentials(): SavedCredentials?
    
    suspend fun clearSavedCredentials()
}
