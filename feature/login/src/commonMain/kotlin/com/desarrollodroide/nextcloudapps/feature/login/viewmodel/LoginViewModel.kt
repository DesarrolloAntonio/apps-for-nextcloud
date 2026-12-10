package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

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
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.ServerValidationResult
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
         * DATA-12: tope del polling del Login Flow v2.
         *
         * `pollLoginFlow` devuelve null tanto para "el usuario aún no ha terminado" (404) como
         * para un 500, un DNS caído o un timeout. El bucle no distinguía, no tenía tope y no
         * tenía deadline: ante un servidor mal configurado giraba PARA SIEMPRE, una petición cada
         * 3 s, hasta que el usuario matara la app — machacando de paso al servidor.
         *
         * El token del flujo de login de Nextcloud caduca a los 20 minutos, así que pasado ese
         * rato seguir preguntando no puede tener éxito ni aunque el servidor conteste.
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
                            LoginUiState.WaitingForBrowserLogin(
                                loginUrl = result.loginFlowUrl,
                                pollEndpoint = result.pollData.endpoint,
                                token = result.pollData.token
                            )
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
     * TODO(Follow-up B): extract into a shared `NetworkErrorClassifier` so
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
                // QA-A1-03: `loginDirect` sólo sabe «es un servidor, sí o no», así que sin red
                // decía «Not a valid Nextcloud server». La validación distingue red, timeout,
                // certificado… y da el mismo mensaje que el campo de la URL.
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
                        // DATA-44: si la sesión no se pudo guardar, NO hay sesión. Antes el
                        // fallo se tragaba en el repositorio y aquí se seguía como si nada: la app
                        // decía «bienvenido», entraba a la pantalla principal, y todo lo de dentro
                        // fallaba sin explicación. Mejor decirlo aquí y dejar al usuario reintentar.
                        val saved = loginUseCase.saveSession(result.account)
                        if (saved.isFailure) {
                            logger.e(saved.exceptionOrNull()) { "No se pudo guardar la sesión" }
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
                            // COMMON-17: se recuerdan servidor y usuario, NUNCA la contraseña.
                            // La sesión ya vive de un app-password revocable; guardar la primaria
                            // sólo servía para prerrellenar el formulario. El repositorio la borra
                            // igualmente, esto es para que aquí también quede dicho.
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
     * Entra con lo que venga de un QR de Nextcloud (*Ajustes → Seguridad → Crear contraseña de
     * aplicación*) o de un deep link `nc://login/…`.
     *
     * El QR **ya trae una contraseña de aplicación hecha**, así que esto es el final del *Login
     * Flow v2* con los datos entrando por la cámara en vez de por el polling: mismo camino que
     * [completeLoginFlow][LoginUseCase.completeLoginFlow], sin navegador y sin tocar jamás la
     * contraseña primaria de la cuenta.
     *
     * **No** es el login manual. El login manual llama a `getapppassword` para *canjear* la
     * contraseña por una de aplicación, y ese endpoint devuelve **403** cuando lo que le mandas ya
     * es una contraseña de aplicación — que es justo el caso del QR. Por ahí el usuario veía «esta
     * cuenta necesita 2FA», que no tiene nada que ver.
     *
     * El texto escaneado se trata como entrada no fiable: cualquier basura acaba en un mensaje,
     * nunca en una petición. Y la contraseña **no** se vuelca al formulario: se usa para entrar y
     * se queda en esta llamada, para que no acabe pintada en pantalla ni en un `LoginFormState`
     * que se loguea entero cuando algo va mal.
     */
    fun loginWithScannedLink(raw: String) {
        when (val link = parseNextcloudLoginLink(raw)) {
            NextcloudLoginLink.NotALoginLink -> {
                logger.d { "QR descartado: no es un enlace de login de Nextcloud" }
                _uiState.update {
                    LoginUiState.Error(
                        "That code isn't a Nextcloud login code. On your server, open " +
                            "Settings → Security → Create new app password to get one."
                    )
                }
            }

            is NextcloudLoginLink.Malformed -> {
                logger.w { "QR de Nextcloud ilegible: ${link.reason}" }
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
        logger.d { "Entrando con credenciales escaneadas: $link" }

        // El servidor y el usuario sí van al formulario: si el login falla, el usuario ve de qué
        // cuenta se trataba y puede corregir a mano en vez de volver a escanear a ciegas.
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
                        // No debería pasar: una contraseña de aplicación se salta el 2FA por
                        // diseño. Si el servidor lo pide igualmente, mejor decirlo que colgarse.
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
                    logger.e(saved.exceptionOrNull()) { "No se pudo guardar la sesión del QR" }
                    _uiState.update {
                        LoginUiState.Error(
                            "Signed in, but the session couldn't be saved on this device. " +
                                "Please try again."
                        )
                    }
                    return@launch
                }

                // `completeLoginFlow` NO comprueba las credenciales: si el servidor las rechaza se
                // traga el fallo y devuelve una cuenta igual, con el nombre de usuario del QR. Sin
                // esta comprobación, un código caducado o ya revocado te metía en la app y todo lo
                // de dentro fallaba sin decir por qué. En el flujo del navegador no hace falta,
                // porque las credenciales acaban de nacer.
                //
                // Ya es seguro llamar dos veces: para cuando llegamos aquí, la contraseña es una de
                // aplicación permanente. El token de un solo uso se gastó antes, en el canje.
                if (!sessionUseCase.validateSession()) {
                    logger.w { "El servidor rechazó las credenciales del QR" }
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
                logger.e(e) { "Login por QR falló: ${e.message}" }
                _uiState.update {
                    LoginUiState.Error(e.message ?: "Login failed. Please scan the code again.")
                }
            }
        }
    }

    /**
     * Saca del enlace la contraseña de aplicación con la que se va a abrir sesión.
     *
     * Los dos QR de Nextcloud llevan lo mismo en el `password:` **pero no valen lo mismo**:
     *
     * - `nc://login/` → ya es una contraseña de aplicación. Se usa tal cual.
     * - `nc://onetime-login/` → es un token de **un solo uso** que sólo sirve para canjearlo en
     *   `GET /ocs/v2.php/core/getapppassword-onetime`. Con él, cualquier otra llamada rebota; ese
     *   fue el «Session validation: invalid» sobre un código recién generado.
     *
     * @return la contraseña con la que seguir, o `null` si ya se ha publicado el error.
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
        logger.w(cause) { "No se pudo canjear el código de un solo uso" }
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

        while (_loginFormState.value.isPolling) {
            // DATA-12: sin este corte, un servidor que nunca completa el flujo deja el login
            // girando indefinidamente y sin un solo mensaje.
            if (Clock.System.now().toEpochMilliseconds() > deadline) {
                logger.w { "Login flow polling agotó el tiempo tras ${POLL_TIMEOUT_MS / 60_000} minutos" }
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
                        // DATA-44: si la sesión no se pudo guardar, NO hay sesión. Antes el
                        // fallo se tragaba en el repositorio y aquí se seguía como si nada: la app
                        // decía «bienvenido», entraba a la pantalla principal, y todo lo de dentro
                        // fallaba sin explicación. Mejor decirlo aquí y dejar al usuario reintentar.
                        val saved = loginUseCase.saveSession(result.account)
                        if (saved.isFailure) {
                            logger.e(saved.exceptionOrNull()) { "No se pudo guardar la sesión" }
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
            }

            delay(POLL_DELAY)
        }
    }

    fun cancelPolling() {
        logger.d { "Cancelling polling..." }
        _loginFormState.update { it.copy(isPolling = false) }
        pollingJob?.cancel()
        pollingJob = null
        _uiState.update { LoginUiState.Empty }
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

        // Clear only password error, keep password for "remember me" scenarios
        _manualLoginState.update {
            it.copy(passwordError = null, usernameError = null)
        }
    }

    /**
     * Loads saved credentials from storage into the form state.
     */
    private suspend fun loadSavedCredentialsToState() {
        val savedCredentials = sessionUseCase.getSavedCredentials()
        if (savedCredentials != null && savedCredentials.rememberCredentials) {
            logger.d { "Found saved credentials for: ${savedCredentials.username}" }
            _loginFormState.update {
                it.copy(serverUrl = savedCredentials.serverUrl)
            }
            _manualLoginState.update {
                it.copy(
                    username = savedCredentials.username,
                    // COMMON-17: el campo llega vacío a propósito; la contraseña se teclea.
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
