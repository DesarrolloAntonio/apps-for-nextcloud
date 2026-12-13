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
     * Canjea la contraseña de un solo uso de un QR `nc://onetime-login/` por una contraseña de
     * aplicación permanente. Devuelve la contraseña nueva, o un fallo si el código ya se usó.
     *
     * Es un paso aparte a propósito: el token del QR **no** vale como credencial para el resto de
     * la API, sólo para este canje.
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
     * DATA-44: devuelve `Result` porque **guardar la sesión puede fallar**.
     *
     * Antes era `Unit` y el fallo se tragaba en un `catch` que sólo escribía en el log: si el
     * Keychain o el almacén seguro no dejaban escribir, la app decía «bienvenido», te llevaba a la
     * pantalla principal… y no había sesión ninguna. Todo lo siguiente fallaba sin explicación, y al
     * reabrir la app te pedía entrar otra vez.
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
