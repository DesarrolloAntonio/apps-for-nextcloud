package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.isValidServerUrl
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.LoginUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.model.isInsecurePublicServer
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.model.ManualLoginState
import com.desarrollodroide.nextcloudapps.feature.login.model.NextcloudLoginLink
import com.desarrollodroide.nextcloudapps.feature.login.model.ServerValidationUiState
import com.desarrollodroide.nextcloudapps.feature.login.model.isRetryable
import com.desarrollodroide.nextcloudapps.feature.login.model.parseNextcloudLoginLink
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.OneTimeCodeAlreadyUsedException
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalTime::class)
class LoginViewModel(
    private val loginUseCase: LoginUseCase,
    private val sessionUseCase: SessionUseCase
) : ViewModel() {

    private val logger = Logger.withTag("LoginViewModel")

    companion object {
        private const val POLL_DELAY = 3000L

        /**
         * Cap on the Login Flow v2 polling.
         *
         * `pollLoginFlow` returns null both for "the user has not finished yet" (404) and for a
         * 500, a DNS failure or a timeout. The loop could not tell them apart and had no cap or
         * deadline: against a misconfigured server it would spin FOREVER, one request every 3 s,
         * until the user killed the app — hammering the server meanwhile.
         *
         * The Nextcloud login flow token expires after 20 minutes, so after that time asking again
         * cannot succeed even if the server answers.
         */
        private const val POLL_TIMEOUT_MS = 20 * 60 * 1000L

        /**
         * How long to wait after the user stops typing before hitting the
         * server with `GET /status.php`. 800 ms is the sweet spot measured
         * in user-testing: short enough to feel live, long enough that the
         * validator doesn't fire on every keystroke in a URL like
         * "h-t-t-p-:-/-/-1-9-2-...".
         */
        private const val URL_VALIDATION_DEBOUNCE_MS = 800L
    }

    // Start with Loading while checking for saved session
    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.Loading)
    val uiState: StateFlow<LoginUiState> = _uiState

    private val _loginFormState = MutableStateFlow(LoginFormState())
    val loginFormState: StateFlow<LoginFormState> = _loginFormState

    private val _manualLoginState = MutableStateFlow(ManualLoginState())
    val manualLoginState: StateFlow<ManualLoginState> = _manualLoginState

    private var pollingJob: Job? = null

    init {
        checkForSavedCredentialsAndSession()
        observeServerUrlForInlineValidation()
    }

    /**
     * Debounced inline validation of the server URL.
     *
     * Triggered as the user types — emits `Checking` after 800 ms of
     * silence, then calls the same structured validator used by
     * [startLoginFlow]. The outcome is rendered inline on the
     * `ServerUrlTextField` (spinner / green check / red X) so the user
     * gets feedback before they ever tap Connect.
     *
     * `collectLatest` cancels an in-flight `validateServer()` call if the
     * user keeps typing — we never show the outcome of a stale URL.
     *
     * `drop(1)` skips the initial default URL emission so we don't fire a
     * validation request the moment the screen opens (that would feel like
     * a mystery spinner). The user has to touch the field first.
     */
    @OptIn(FlowPreview::class)
    private fun observeServerUrlForInlineValidation() {
        viewModelScope.launch {
            _loginFormState
                .map { it.serverUrl.trim() }
                .distinctUntilChanged()
                .drop(1)
                .debounce(URL_VALIDATION_DEBOUNCE_MS)
                .collectLatest { url ->
                    when {
                        url.isEmpty() -> _loginFormState.update {
                            it.copy(serverValidation = ServerValidationUiState.Idle)
                        }
                        !url.isValidServerUrl() -> _loginFormState.update {
                            // Syntactic error already surfaced via urlError
                            // — no reason to also show a red X for the same
                            // condition.
                            it.copy(serverValidation = ServerValidationUiState.Idle)
                        }
                        else -> runInlineValidation(url)
                    }
                }
        }
    }

    private suspend fun runInlineValidation(url: String) {
        _loginFormState.update {
            it.copy(serverValidation = ServerValidationUiState.Checking)
        }

        val result = try {
            loginUseCase.validateServer(url)
        } catch (e: Exception) {
            logger.w(e) { "Inline validation threw unexpectedly" }
            ServerValidationResult.Unknown(cause = e.message)
        }

        val uiState = when (result) {
            is ServerValidationResult.Valid ->
                ServerValidationUiState.Valid(version = result.versionString)
            else ->
                ServerValidationUiState.Invalid(
                    message = result.toUserMessage(),
                    retryable = result.isRetryable()
                )
        }
        logger.d { "Inline validation result for $url -> $uiState" }
        _loginFormState.update { it.copy(serverValidation = uiState) }
    }

    private fun checkForSavedCredentialsAndSession() {
        viewModelScope.launch {
            try {
                val currentSession = sessionUseCase.getCurrentSession()
                if (currentSession != null) {
                    logger.d { "Found existing session for: ${currentSession.username}" }
                    
                    val isValid = sessionUseCase.validateSession()
                    
                    if (isValid) {
                        val user = User(
                            id = currentSession.id,
                            username = currentSession.username,
                            displayName = currentSession.displayName ?: currentSession.username,
                            email = currentSession.email,
                            avatarUrl = currentSession.avatarUrl
                        )
                        _uiState.update { LoginUiState.Success(user) }
                        return@launch
                    } else {
                        logger.d { "Session invalid, clearing..." }
                        sessionUseCase.clearPersistedSession()
                    }
                }
                
                loadSavedCredentialsToState()
                
                _uiState.update { LoginUiState.Empty }
                
            } catch (e: Exception) {
                logger.e(e) { "Error checking existing session" }
                _uiState.update { LoginUiState.Empty }
            }
        }
    }


    fun updateServerUrl(newUrl: String) {
        // Clear any stale validation outcome immediately so the user doesn't
        // see a green check for the OLD value while typing a new one. The
        // debounce observer will re-validate 800 ms after they stop typing.
        val previous = _loginFormState.value
        val newValidation = if (previous.serverUrl == newUrl) {
            previous.serverValidation
        } else {
            ServerValidationUiState.Idle
        }
        _loginFormState.value = previous.copy(
            serverUrl = newUrl,
            urlError = newUrl.isNotBlank() && !newUrl.isValidServerUrl(),
            serverValidation = newValidation,
            insecureConnectionWarning = isInsecurePublicServer(newUrl),
        )
    }

    fun updateUsername(newUsername: String) {
        _manualLoginState.update { 
            it.copy(
                username = newUsername,
                usernameError = null
            )
        }
    }

    fun updatePassword(newPassword: String) {
        _manualLoginState.update { 
            it.copy(
                password = newPassword,
                passwordError = null
            )
        }
    }
    
    fun updateManualUsername(newUsername: String) {
        updateUsername(newUsername)
    }
    
    fun updateManualPassword(newPassword: String) {
        updatePassword(newPassword)
    }
    
    fun updateRememberSession(remember: Boolean) {
        _manualLoginState.update { 
            it.copy(rememberSession = remember)
        }
    }
    
    fun toggleManualLogin() {
        _manualLoginState.update { 
            it.copy(isVisible = !it.isVisible)
        }
    }
    
    fun dismissWebView() {
        cancelPolling()
    }

    fun startLoginFlow() {
        val serverUrl = loginFormState.value.serverUrl
        
        if (serverUrl.isBlank()) {
            _loginFormState.update { it.copy(urlError = true) }
            return
        }
        
        if (!serverUrl.isValidServerUrl()) {
            _loginFormState.update { it.copy(urlError = true) }
            return
        }
        
        logger.d { "Starting Login Flow v2 with URL: $serverUrl" }
        logger.d { "Remember session is set to: ${_manualLoginState.value.rememberSession}" }
        
        _uiState.update { LoginUiState.CheckingServer }

        viewModelScope.launch {
            try {
                // Pre-OAuth structured validation. Fails fast with a tailored
                // message instead of dropping the user into a broken OAuth flow.
                val validation = loginUseCase.validateServer(serverUrl)
                if (validation !is ServerValidationResult.Valid) {
                    val message = validation.toUserMessage()
                    logger.w { "Server validation failed: $validation -> \"$message\"" }
                    _uiState.update { LoginUiState.Error(message) }
                    return@launch
                }
                logger.d {
                    "Server OK: ${validation.productName} ${validation.versionString}"
                }

                val result = loginUseCase.startLoginFlow(serverUrl)

                when (result) {
                    is AuthResult.Requires2FA -> {
                        logger.d { "Login Flow started successfully" }
                        logger.d { "Poll endpoint: ${result.pollData.endpoint}" }

                        // Guard against the `overwrite.cli.url` trap (the server builds
                        // the poll URL from that setting, not from the host we used): probe the poll
                        // endpoint the server just gave us before entering the
                        // polling loop. If it's unreachable we'd otherwise hang
                        // silently for minutes showing the webview.
                        val pollUrl = result.pollData.endpoint
                        val pollReachable = loginUseCase.probeLoginEndpoint(pollUrl)
                        if (pollReachable !is ServerValidationResult.Valid) {
                            logger.w {
                                "Poll endpoint unreachable: $pollUrl, result=$pollReachable"
                            }
                            _uiState.update {
                                LoginUiState.Error(pollReachable.toPollEndpointMessage(pollUrl))
                            }
                            return@launch
                        }

                        _uiState.update {
                            LoginUiState.WaitingForBrowserLogin(result.loginFlowUrl)
                        }

                        startPolling(
                            pollEndpoint = result.pollData.endpoint,
                            token = result.pollData.token,
                            serverUrl = serverUrl
                        )
                    }
                    is AuthResult.Success -> {
                        handleLoginSuccess(result.account)
                    }
                    is AuthResult.Error -> {
                        _uiState.update { LoginUiState.Error(result.message) }
                    }
                }
            } catch (e: Exception) {
                logger.e(e) { "Error starting login flow: ${e.message}" }
                _uiState.update { LoginUiState.Error(e.message ?: "Unknown error occurred") }
            }
        }
    }

    /**
     * Translates each [ServerValidationResult] case into a short,
     * actionable message for the Snackbar on the login screen.
     *
     * TODO: extract into a shared `NetworkErrorClassifier` so
     * the same logic can classify errors beyond the login flow, and route
     * strings through Compose Resources for localisation.
     */
    private fun ServerValidationResult.toUserMessage(): String = when (this) {
        is ServerValidationResult.Valid ->
            "Connected to Nextcloud $versionString."
        ServerValidationResult.InvalidUrl ->
            "Please enter a valid server URL."
        ServerValidationResult.UnknownHost ->
            "We can't find that server address. Check the URL or your network."
        ServerValidationResult.ConnectionTimeout ->
            "The server isn't responding. Is it online and reachable from this network?"
        ServerValidationResult.RequestTimeout ->
            "The server is taking too long to respond. Try again in a moment."
        is ServerValidationResult.TlsFailure ->
            "Secure connection failed. The server's certificate may be self-signed or expired."
        ServerValidationResult.NotNextcloud ->
            "That address doesn't look like a Nextcloud server."
        ServerValidationResult.NotInstalled ->
            "Nextcloud is reachable but not fully installed yet. Finish the web installer first."
        ServerValidationResult.MaintenanceMode ->
            "The server is in maintenance mode. Try again later."
        is ServerValidationResult.ServerError ->
            "The server returned an error ($statusCode). Try again in a moment."
        is ServerValidationResult.ClientError ->
            "The server rejected the request ($statusCode). Check the URL or ask your admin."
        is ServerValidationResult.Unknown ->
            "Couldn't verify the server. ${cause.orEmpty()}".trim()
    }

    /**
     * Tailored message for the post-`/login/v2` endpoint probe. The server
     * is reachable (we just got a 200 back from it) but it told us to poll a
     * URL we can't reach — almost always an `overwrite.cli.url` issue.
     */
    private fun ServerValidationResult.toPollEndpointMessage(pollUrl: String): String {
        val reason = when (this) {
            ServerValidationResult.UnknownHost ->
                "the app can't resolve the address \"$pollUrl\""
            ServerValidationResult.ConnectionTimeout ->
                "the app can't connect to \"$pollUrl\""
            ServerValidationResult.RequestTimeout ->
                "\"$pollUrl\" is not responding in time"
            is ServerValidationResult.TlsFailure ->
                "the TLS handshake to \"$pollUrl\" failed"
            else -> "\"$pollUrl\" is not reachable"
        }
        return "Login succeeded in the browser, but $reason. " +
            "Ask your server admin to check `overwrite.cli.url` in Nextcloud's config.php."
    }

    fun performManualLogin() {
        val serverUrl = loginFormState.value.serverUrl
        val username = manualLoginState.value.username
        val password = manualLoginState.value.password
        val rememberSession = manualLoginState.value.rememberSession
        
        var hasError = false
        
        if (serverUrl.isBlank() || !serverUrl.isValidServerUrl()) {
            _loginFormState.update { it.copy(urlError = true) }
            hasError = true
        }
        
        if (username.isBlank()) {
            _manualLoginState.update { it.copy(usernameError = "Username is required") }
            hasError = true
        }
        
        if (password.isBlank()) {
            _manualLoginState.update { it.copy(passwordError = "Password is required") }
            hasError = true
        }
        
        if (hasError) {
            return
        }
        
        logger.d { "Performing manual login for user: $username (remember: $rememberSession)" }
        _uiState.update { LoginUiState.Loading }

        viewModelScope.launch {
            try {
                // `loginDirect` only knows "is it a server, yes or no", so without a network it said
                // "Not a valid Nextcloud server". The validation tells network, timeout,
                // certificate… apart and gives the same message as the URL field.
                val validation = loginUseCase.validateServer(serverUrl)
                if (validation !is ServerValidationResult.Valid) {
                    _uiState.update { LoginUiState.Error(validation.toUserMessage()) }
                    return@launch
                }
                val result = loginUseCase.loginDirect(
                    serverUrl = serverUrl,
                    username = username,
                    password = password
                )
                
                when (result) {
                    is AuthResult.Success -> {
                        // If the session could not be saved, there is NO session. If the failure
                        // were swallowed in the repository and we carried on as if nothing happened,
                        // the app would say "welcome", open the main screen, and everything inside
                        // would fail without explanation. Better to say it here and let the user
                        // try again.
                        val saved = loginUseCase.saveSession(result.account)
                        if (saved.isFailure) {
                            logger.e(saved.exceptionOrNull()) { "Could not save the session" }
                            _uiState.update {
                                LoginUiState.Error(
                                    "Signed in, but the session couldn't be saved on this device. " +
                                        "Please try again."
                                )
                            }
                            _loginFormState.update { it.copy(isPolling = false) }
                            return@launch
                        }

                        if (rememberSession) {
                            // Server and username are remembered, NEVER the password. The session
                            // already lives on a revocable app password; storing the primary one
                            // would only serve to prefill the form. The repository drops it anyway,
                            // this is so it is also stated here.
                            val credentials = SavedCredentials(
                                serverUrl = serverUrl,
                                username = username,
                                rememberCredentials = true
                            )
                            loginUseCase.saveCredentials(credentials)
                        } else {
                            loginUseCase.clearSavedCredentials()
                        }

                        handleLoginSuccess(result.account)
                    }
                    is AuthResult.Error -> {
                        _uiState.update { LoginUiState.Error(result.message) }
                    }
                    is AuthResult.Requires2FA -> {
                        _uiState.update { 
                            LoginUiState.Error("This account requires 2FA. Please use the standard login flow.")
                        }
                    }
                }
            } catch (e: Exception) {
                logger.e(e) { "Manual login failed: ${e.message}" }
                _uiState.update { 
                    LoginUiState.Error(e.message ?: "Login failed. Please check your credentials.")
                }
            }
        }
    }

    /**
     * Signs in with whatever comes from a Nextcloud QR (*Settings → Security → Create app
     * password*) or from an `nc://login/…` deep link.
     *
     * The QR **already carries a ready-made app password**, so this is the end of *Login Flow v2*
     * with the data coming in through the camera instead of through polling: same path as
     * [completeLoginFlow][LoginUseCase.completeLoginFlow], without a browser and without ever
     * touching the account's primary password.
     *
     * It is **not** the manual login. The manual login calls `getapppassword` to *exchange* the
     * password for an app password, and that endpoint returns **403** when what you send is already
     * an app password — which is exactly the QR case. The user used to see "this account needs
     * 2FA", which has nothing to do with it.
     *
     * The scanned text is treated as untrusted input: any garbage ends in a message, never in a
     * request. And the password is **not** copied into the form: it is used to sign in and stays
     * in this call, so it does not end up on screen or in a `LoginFormState` that gets logged in
     * full when something goes wrong.
     */
    fun loginWithScannedLink(raw: String) {
        when (val link = parseNextcloudLoginLink(raw)) {
            NextcloudLoginLink.NotALoginLink -> {
                logger.d { "QR discarded: not a Nextcloud login link" }
                _uiState.update {
                    LoginUiState.Error(
                        "That code isn't a Nextcloud login code. On your server, open " +
                            "Settings → Security → Create new app password to get one."
                    )
                }
            }

            is NextcloudLoginLink.Malformed -> {
                logger.w { "Unreadable Nextcloud QR: ${link.reason}" }
                _uiState.update {
                    LoginUiState.Error(
                        "That Nextcloud login code is incomplete or damaged. Generate a new one " +
                            "and scan it again."
                    )
                }
            }

            is NextcloudLoginLink.Valid -> signInWithScannedCredentials(link)
        }
    }

    private fun signInWithScannedCredentials(link: NextcloudLoginLink.Valid) {
        logger.d { "Signing in with scanned credentials: $link" }

        // Server and username do go into the form: if the login fails, the user sees which account
        // it was and can fix it by hand instead of scanning blindly again.
        updateServerUrl(link.serverUrl)
        _manualLoginState.update { it.copy(username = link.loginName, usernameError = null) }
        _uiState.update { LoginUiState.Loading }

        viewModelScope.launch {
            try {
                val appPassword = resolveAppPassword(link) ?: return@launch

                val result = loginUseCase.completeLoginFlow(
                    pollResponse = PollResponse(
                        server = link.serverUrl,
                        loginName = link.loginName,
                        appPassword = appPassword
                    ),
                    originalServerUrl = link.serverUrl
                )

                val account = when (result) {
                    is AuthResult.Success -> result.account
                    is AuthResult.Error -> {
                        _uiState.update { LoginUiState.Error(result.message) }
                        return@launch
                    }
                    is AuthResult.Requires2FA -> {
                        // Should not happen: an app password skips 2FA by design. If the server
                        // asks for it anyway, better to say so than to hang.
                        _uiState.update {
                            LoginUiState.Error(
                                "The server asked for a second factor, which an app password " +
                                    "shouldn't need. Sign in with the browser instead."
                            )
                        }
                        return@launch
                    }
                }

                val saved = loginUseCase.saveSession(account)
                if (saved.isFailure) {
                    logger.e(saved.exceptionOrNull()) { "Could not save the QR session" }
                    _uiState.update {
                        LoginUiState.Error(
                            "Signed in, but the session couldn't be saved on this device. " +
                                "Please try again."
                        )
                    }
                    return@launch
                }

                // `completeLoginFlow` does NOT check the credentials: if the server rejects them it
                // swallows the failure and returns an account anyway, with the username from the QR.
                // Without this check, an expired or revoked code let you into the app and everything
                // inside failed without saying why. The browser flow does not need it, because the
                // credentials have just been created.
                //
                // It is safe to call twice: by now the password is a permanent app password. The
                // one-time token was spent earlier, in the exchange.
                if (!sessionUseCase.validateSession()) {
                    logger.w { "The server rejected the QR credentials" }
                    sessionUseCase.clearPersistedSession()
                    _uiState.update {
                        LoginUiState.Error(
                            "The server rejected that login code. It may have already been used " +
                                "or revoked — generate a new one and scan it again."
                        )
                    }
                    return@launch
                }

                if (_manualLoginState.value.rememberSession) {
                    loginUseCase.saveCredentials(
                        SavedCredentials(
                            serverUrl = link.serverUrl,
                            username = link.loginName,
                            rememberCredentials = true
                        )
                    )
                }

                handleLoginSuccess(account)
            } catch (e: Exception) {
                logger.e(e) { "QR login failed: ${e.message}" }
                _uiState.update {
                    LoginUiState.Error(e.message ?: "Login failed. Please scan the code again.")
                }
            }
        }
    }

    /**
     * Gets from the link the app password the session will be opened with.
     *
     * Both Nextcloud QR codes carry the same thing in `password:` **but they are not worth the
     * same**:
     *
     * - `nc://login/` → already an app password. Used as is.
     * - `nc://onetime-login/` → a **one-time** token that is only good for exchanging at
     *   `GET /ocs/v2.php/core/getapppassword-onetime`. With it, any other call is rejected; that
     *   was the "Session validation: invalid" on a freshly generated code.
     *
     * @return the password to continue with, or `null` if the error has already been published.
     */
    private suspend fun resolveAppPassword(link: NextcloudLoginLink.Valid): String? {
        if (!link.isOneTimeCode) return link.password

        val exchanged = loginUseCase.exchangeOneTimePassword(
            serverUrl = link.serverUrl,
            loginName = link.loginName,
            oneTimePassword = link.password
        )

        exchanged.getOrNull()?.let { return it }

        val cause = exchanged.exceptionOrNull()
        logger.w(cause) { "Could not exchange the one-time code" }
        _uiState.update {
            LoginUiState.Error(
                if (cause is OneTimeCodeAlreadyUsedException) {
                    "That login code has already been used. Generate a new one on your server and " +
                        "scan it again."
                } else {
                    cause?.message ?: "Couldn't use that login code. Generate a new one and try again."
                }
            )
        }
        return null
    }

    private fun startPolling(
        pollEndpoint: String,
        token: String,
        serverUrl: String
    ) {
        _loginFormState.update { it.copy(isPolling = true) }

        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            pollLoginServer(pollEndpoint, token, serverUrl)
        }
    }

    private suspend fun pollLoginServer(
        pollEndpoint: String,
        token: String,
        serverUrl: String
    ) {
        val deadline = Clock.System.now().toEpochMilliseconds() + POLL_TIMEOUT_MS

        while (true) {
            // Closing the window right after authorising is the usual thing to do, so it is asked one last time.
            val isLastTry = !_loginFormState.value.isPolling
            // Without this cut-off, a server that never completes the flow leaves the login
            // spinning indefinitely without a single message.
            if (Clock.System.now().toEpochMilliseconds() > deadline) {
                logger.w { "Login flow polling timed out after ${POLL_TIMEOUT_MS / 60_000} minutes" }
                _uiState.update {
                    LoginUiState.Error(
                        "The login didn't complete in time. Check the server and try again."
                    )
                }
                _loginFormState.update { it.copy(isPolling = false) }
                return
            }

            val response = loginUseCase.pollLoginFlow(pollEndpoint, token)

            if (response != null) {
                logger.d { "Poll successful! Got credentials for: ${response.loginName}" }

                val result = loginUseCase.completeLoginFlow(response, serverUrl)

                when (result) {
                    is AuthResult.Success -> {
                        // If the session could not be saved, there is NO session. If the failure
                        // were swallowed in the repository and we carried on as if nothing happened,
                        // the app would say "welcome", open the main screen, and everything inside
                        // would fail without explanation. Better to say it here and let the user
                        // try again.
                        val saved = loginUseCase.saveSession(result.account)
                        if (saved.isFailure) {
                            logger.e(saved.exceptionOrNull()) { "Could not save the session" }
                            _uiState.update {
                                LoginUiState.Error(
                                    "Signed in, but the session couldn't be saved on this device. " +
                                        "Please try again."
                                )
                            }
                            _loginFormState.update { it.copy(isPolling = false) }
                            return
                        }

                        if (!_manualLoginState.value.rememberSession) {
                            loginUseCase.clearSavedCredentials()
                        }

                        handleLoginSuccess(result.account)
                        _loginFormState.update { it.copy(isPolling = false) }
                        return
                    }
                    is AuthResult.Error -> {
                        logger.e { "Failed to complete login flow: ${result.message}" }
                        _uiState.update { LoginUiState.Error(result.message) }
                        _loginFormState.update { it.copy(isPolling = false) }
                        return
                    }
                    is AuthResult.Requires2FA -> {
                        _loginFormState.update { it.copy(isPolling = false) }
                        return
                    }
                }
            } else {
                logger.d { "Poll returned null, user hasn't completed login yet" }
                if (isLastTry) return
            }

            withTimeoutOrNull(POLL_DELAY) { _loginFormState.first { !it.isPolling } }
        }
    }

    /** The window was closed. The job ends by itself after a last try, see [pollLoginServer]. */
    fun cancelPolling() {
        logger.d { "Cancelling polling..." }
        // Before waking up the job, which may end in a session.
        _uiState.update { LoginUiState.Empty }
        _loginFormState.update { it.copy(isPolling = false) }
    }

    private fun handleLoginSuccess(account: NextcloudAccount) {
        logger.d { "Login successful for user: ${account.username}" }

        val user = User(
            id = account.id,
            username = account.username,
            displayName = account.displayName ?: account.username,
            email = account.email,
            avatarUrl = account.avatarUrl
        )

        _uiState.update { LoginUiState.Success(user) }

        // This outlives the login screen on iOS, and the password is not needed any more.
        _manualLoginState.update {
            it.copy(password = "", passwordError = null, usernameError = null)
        }
    }

    /**
     * Loads saved credentials from storage into the form state.
     */
    private suspend fun loadSavedCredentialsToState() {
        val savedCredentials = sessionUseCase.getSavedCredentials()
        if (savedCredentials != null && savedCredentials.rememberCredentials) {
            logger.d { "Found saved credentials for: ${savedCredentials.username}" }
            // As if it were typed, so that an `http://` server carries its warning.
            updateServerUrl(savedCredentials.serverUrl)
            _manualLoginState.update {
                it.copy(
                    username = savedCredentials.username,
                    // The field is empty on purpose; the password is typed.
                    password = "",
                    rememberSession = true
                )
            }
        }
    }

    /**
     * Reloads saved credentials from storage.
     * Call this when returning to the login screen after logout.
     */
    fun reloadSavedCredentials() {
        viewModelScope.launch {
            try {
                loadSavedCredentialsToState()
                _uiState.update { LoginUiState.Empty }
            } catch (e: Exception) {
                logger.e(e) { "Error reloading saved credentials" }
            }
        }
    }

    fun clearErrors() {
        if (_uiState.value is LoginUiState.Error) {
            _uiState.update { LoginUiState.Empty }
        }
        _loginFormState.update {
            it.copy(urlError = false)
        }
        _manualLoginState.update {
            it.copy(
                usernameError = null,
                passwordError = null
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        pollingJob?.cancel()
    }
}
