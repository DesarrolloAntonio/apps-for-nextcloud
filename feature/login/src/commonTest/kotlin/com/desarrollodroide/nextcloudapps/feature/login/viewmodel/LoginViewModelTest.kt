package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.LoginUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.ServerValidationUiState
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.PollEndpoint
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var loginUseCase: LoginUseCase
    private lateinit var sessionUseCase: SessionUseCase

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository()
        loginUseCase = LoginUseCase(authRepo)
        sessionUseCase =
            SessionUseCase(authRepo, offlineModules = listOf(FakeOfflineModule { unsent }), clearWebViewCookies = {})
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = LoginViewModel(loginUseCase, sessionUseCase)

    // MARK: - Init behavior

    @Test
    fun `init with no session shows Empty state`() = runTest {
        authRepo.currentSession = null

        val viewModel = createViewModel()

        assertIs<LoginUiState.Empty>(viewModel.uiState.value)
    }

    @Test
    fun `a stored session goes in without waiting for the server`() = runTest {
        authRepo.currentSession = testAccount(username = "saveduser", displayName = "Saved User")
        authRepo.validateSessionGate = CompletableDeferred()

        val viewModel = createViewModel()

        assertIs<LoginUiState.Success>(viewModel.uiState.value)
        assertEquals(1, authRepo.validateSessionCalls, "it is checked anyway: a 401 asks to sign in again")
    }

    @Test
    fun `a stored session the server rejects is not deleted here`() = runTest {
        // The dialog of the rejected session decides, and it keeps the local data.
        authRepo.currentSession = testAccount()
        authRepo.validateSessionResult = false

        val viewModel = createViewModel()

        assertIs<LoginUiState.Success>(viewModel.uiState.value)
        assertEquals(0, authRepo.clearSessionCalls.size)
    }

    @Test
    fun `logging in with remember me never stores the password`() = runTest {
        // The login already swaps the primary password for a revocable app password and that is the
        // one the session uses; also storing the primary one would only serve to prefill the form.
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateManualUsername("user")
        viewModel.updateManualPassword("my-real-password")
        viewModel.updateRememberSession(true)
        viewModel.performManualLogin()

        val saved = authRepo.savedCredentials
        assertNotNull(saved)
        assertEquals("user", saved.username)
        assertEquals("", saved.password, "the primary password must not end up on disk")
    }

    @Test
    fun `manual login without network blames the network - not the server`() = runTest {
        // `loginDirect` only knows "it is not a server", so without a network its message would be
        // "Not a valid Nextcloud server".
        authRepo.currentSession = null
        authRepo.validateServerResult = ServerValidationResult.UnknownHost
        authRepo.loginDirectResult = AuthResult.Error(UiText.Raw("Not a valid Nextcloud server"))
        val viewModel = createViewModel()

        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateManualUsername("user")
        viewModel.updateManualPassword("secret")
        viewModel.performManualLogin()

        val state = assertIs<LoginUiState.Error>(viewModel.uiState.value)
        assertEquals(UiMessage.SERVER_NOT_FOUND.text(), state.message)
    }

    // ── If the session is not saved, the login is not declared successful ──

    @Test
    fun `if the session cannot be saved the login is not accepted`() = runTest {
        // The secure store can fail. Going on as if nothing happened would open the main screen with everything inside
        // failing for no visible reason.
        authRepo.currentSession = null
        authRepo.saveSessionResult = Result.failure(IllegalStateException("Keychain unavailable"))
        val viewModel = createViewModel()

        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateManualUsername("user")
        viewModel.updateManualPassword("pass")
        viewModel.performManualLogin()

        val state = viewModel.uiState.value
        assertTrue(state is LoginUiState.Error, "the login cannot be accepted without a session")
    }

    // ── What another account has not uploaded ──

    private var unsent = 0

    private fun signInWithChangesOfAnother(): LoginViewModel {
        authRepo.currentSession = null
        authRepo.localDataOwner = testAccount(username = "antonio").copy(serverUrl = "https://cloud.example.com")
        unsent = 2
        return createViewModel().apply {
            updateServerUrl("https://cloud.example.com")
            updateManualUsername("user")
            updateManualPassword("pass")
            performManualLogin()
        }
    }

    @Test
    fun `it says what would be lost and whose it is before signing in`() = runTest {
        val viewModel = signInWithChangesOfAnother()

        assertEquals(
            UiMessage.LOGIN_LOSES_CHANGES.count(2, "antonio@cloud.example.com"),
            viewModel.loginFormState.value.changesToLose
        )
        assertEquals(0, authRepo.saveSessionCalls.size)
    }

    @Test
    fun `cancelling keeps everything and stays in the login`() = runTest {
        val viewModel = signInWithChangesOfAnother()

        viewModel.answerChangesToLose(isLosingThem = false)

        assertNull(viewModel.loginFormState.value.changesToLose)
        assertIs<LoginUiState.Empty>(viewModel.uiState.value)
        assertEquals(0, authRepo.saveSessionCalls.size)
        assertEquals("antonio", authRepo.localDataOwner?.username)
    }

    @Test
    fun `going on signs in`() = runTest {
        val viewModel = signInWithChangesOfAnother()

        viewModel.answerChangesToLose(isLosingThem = true)

        assertNull(viewModel.loginFormState.value.changesToLose)
        assertIs<LoginUiState.Success>(viewModel.uiState.value)
        assertEquals(1, authRepo.saveSessionCalls.size)
    }

    @Test
    fun `with the session saved the login does succeed`() = runTest {
        // The positive counterpart: without it, the test above would pass even if the login were
        // broken for any other reason.
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateManualUsername("user")
        viewModel.updateManualPassword("pass")
        viewModel.performManualLogin()

        assertTrue(
            viewModel.uiState.value !is LoginUiState.Error,
            "with the session saved there should be no error: ${viewModel.uiState.value}"
        )
        assertEquals(1, authRepo.saveSessionCalls.size)
    }

    @Test
    fun `init loads saved credentials into form state`() = runTest {
        authRepo.currentSession = null
        authRepo.savedCredentials = testCredentials(
            serverUrl = "https://saved.server.com",
            username = "saveduser",
            password = "savedpass",
            rememberCredentials = true
        )

        val viewModel = createViewModel()

        assertEquals("https://saved.server.com", viewModel.loginFormState.value.serverUrl)
        assertEquals("saveduser", viewModel.manualLoginState.value.username)
        // "Remember me" remembers server and username, NEVER the password: it is the user's PRIMARY one, and keeping it
        // on the device would only save them typing it.
        assertEquals("", viewModel.manualLoginState.value.password)
        assertTrue(viewModel.manualLoginState.value.rememberSession)
    }

    @Test
    fun `init does not load credentials when rememberCredentials is false`() = runTest {
        authRepo.currentSession = null
        authRepo.savedCredentials = testCredentials(rememberCredentials = false)

        val viewModel = createViewModel()

        // Credentials should not be loaded when rememberCredentials is false
        assertEquals("", viewModel.manualLoginState.value.username)
    }

    // MARK: - Form updates

    @Test
    fun `updateServerUrl sets URL in form state`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.updateServerUrl("https://my.cloud.com")

        assertEquals("https://my.cloud.com", viewModel.loginFormState.value.serverUrl)
        assertFalse(viewModel.loginFormState.value.urlError)
    }

    @Test
    fun `updateServerUrl with invalid URL sets error`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.updateServerUrl("not a url")

        assertTrue(viewModel.loginFormState.value.urlError)
    }

    // The answer about an address arrives when another one is already typed, in the pause before that one is checked.

    private fun validationOf(viewModel: LoginViewModel) = viewModel.loginFormState.value.serverValidation

    @Test
    fun `the answer about the previous address is not shown with the new one`() = runTest {
        authRepo.validateServerGate = CompletableDeferred()
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://old.example.com")
        advanceTimeBy(1_000)
        assertEquals(ServerValidationUiState.Checking, validationOf(viewModel))

        viewModel.updateServerUrl("https://new.example.com")
        authRepo.validateServerGate?.complete(Unit)
        advanceTimeBy(100)

        assertEquals(ServerValidationUiState.Idle, validationOf(viewModel))
    }

    @Test
    fun `the new address gets its own answer`() = runTest {
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://old.example.com")
        advanceTimeBy(1_000)

        viewModel.updateServerUrl("https://new.example.com")
        advanceTimeBy(1_000)

        assertEquals(listOf("https://old.example.com", "https://new.example.com"), authRepo.validateServerCalls)
        assertEquals(ServerValidationUiState.Valid(version = "33.0.0"), validationOf(viewModel))
    }

    @Test
    fun `updateUsername sets username and clears error`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.updateUsername("newuser")

        assertEquals("newuser", viewModel.manualLoginState.value.username)
        assertEquals(null, viewModel.manualLoginState.value.usernameError)
    }

    @Test
    fun `updatePassword sets password and clears error`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.updatePassword("newpass")

        assertEquals("newpass", viewModel.manualLoginState.value.password)
        assertEquals(null, viewModel.manualLoginState.value.passwordError)
    }

    @Test
    fun `toggleManualLogin toggles visibility`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        assertFalse(viewModel.manualLoginState.value.isVisible)
        viewModel.toggleManualLogin()
        assertTrue(viewModel.manualLoginState.value.isVisible)
        viewModel.toggleManualLogin()
        assertFalse(viewModel.manualLoginState.value.isVisible)
    }

    @Test
    fun `updateRememberSession sets remember flag`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.updateRememberSession(true)
        assertTrue(viewModel.manualLoginState.value.rememberSession)

        viewModel.updateRememberSession(false)
        assertFalse(viewModel.manualLoginState.value.rememberSession)
    }

    // MARK: - startLoginFlow

    @Test
    fun `startLoginFlow with blank URL sets error`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()
        viewModel.updateServerUrl("")

        viewModel.startLoginFlow()

        assertTrue(viewModel.loginFormState.value.urlError)
    }

    @Test
    fun `startLoginFlow with invalid URL sets error`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()
        viewModel.updateServerUrl("http:// invalid url")

        viewModel.startLoginFlow()

        assertTrue(viewModel.loginFormState.value.urlError)
    }

    @Test
    fun `startLoginFlow with invalid server shows error`() = runTest {
        authRepo.currentSession = null
        // `startLoginFlow` first validates with `validateServer`: a concrete failure from it runs the Error branch.
        authRepo.validateServerResult =
            com.desarrollodroide.nextcloudapps.model.ServerValidationResult.UnknownHost
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://not-nextcloud.com")

        viewModel.startLoginFlow()

        assertIs<LoginUiState.Error>(viewModel.uiState.value)
    }

    @Test
    fun `startLoginFlow with Requires2FA and successful poll completes login`() = runTest {
        authRepo.currentSession = null
        authRepo.verifyServerResult = true
        authRepo.startLoginFlowResult = AuthResult.Requires2FA(
            loginFlowUrl = "https://cloud.example.com/login/flow",
            pollData = PollEndpoint(token = "tok123", endpoint = "https://cloud.example.com/poll")
        )
        // Make polling return immediately so the loop exits
        authRepo.pollLoginFlowResult = PollResponse(
            server = "https://cloud.example.com",
            loginName = "flowuser",
            appPassword = "app-pass"
        )
        authRepo.createAccountResult = testAccount(username = "flowuser")
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")

        viewModel.startLoginFlow()

        assertIs<LoginUiState.Success>(viewModel.uiState.value)
        assertEquals("flowuser", authRepo.saveSessionCalls.single().username)
    }

    @Test
    fun `startLoginFlow with direct success shows Success`() = runTest {
        authRepo.currentSession = null
        authRepo.verifyServerResult = true
        val account = testAccount(username = "flowuser")
        authRepo.startLoginFlowResult = AuthResult.Success(account)
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")

        viewModel.startLoginFlow()

        assertIs<LoginUiState.Success>(viewModel.uiState.value)
    }

    @Test
    fun `startLoginFlow with error result shows Error`() = runTest {
        authRepo.currentSession = null
        authRepo.verifyServerResult = true
        authRepo.startLoginFlowResult = AuthResult.Error(UiText.Raw("Server error"))
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")

        viewModel.startLoginFlow()

        val state = viewModel.uiState.value
        assertIs<LoginUiState.Error>(state)
        assertEquals(UiText.Raw("Server error"), state.message)
    }

    // MARK: - performManualLogin

    @Test
    fun `performManualLogin with blank fields sets errors`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()
        viewModel.updateServerUrl("")
        viewModel.updateUsername("")
        viewModel.updatePassword("")

        viewModel.performManualLogin()

        assertTrue(viewModel.loginFormState.value.urlError)
        assertEquals(UiMessage.USERNAME_REQUIRED.text(), viewModel.manualLoginState.value.usernameError)
        assertEquals(UiMessage.PASSWORD_REQUIRED.text(), viewModel.manualLoginState.value.passwordError)
    }

    @Test
    fun `performManualLogin with valid data and success shows Success`() = runTest {
        authRepo.currentSession = null
        val account = testAccount(username = "manualuser")
        authRepo.loginDirectResult = AuthResult.Success(account)
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateUsername("manualuser")
        viewModel.updatePassword("pass123")

        viewModel.performManualLogin()

        assertIs<LoginUiState.Success>(viewModel.uiState.value)
        assertEquals(1, authRepo.saveSessionCalls.size)
    }

    @Test
    fun `performManualLogin with remember saves credentials`() = runTest {
        authRepo.currentSession = null
        authRepo.loginDirectResult = AuthResult.Success(testAccount())
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateUsername("user")
        viewModel.updatePassword("pass")
        viewModel.updateRememberSession(true)

        viewModel.performManualLogin()

        assertEquals(1, authRepo.saveCredentialsCalls.size)
    }

    @Test
    fun `performManualLogin without remember clears credentials`() = runTest {
        authRepo.currentSession = null
        authRepo.loginDirectResult = AuthResult.Success(testAccount())
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateUsername("user")
        viewModel.updatePassword("pass")
        viewModel.updateRememberSession(false)

        viewModel.performManualLogin()

        assertEquals(1, authRepo.clearSavedCredentialsCalls.size)
    }

    @Test
    fun `performManualLogin with error shows Error state`() = runTest {
        authRepo.currentSession = null
        authRepo.loginDirectResult = AuthResult.Error(UiText.Raw("Invalid credentials"))
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateUsername("user")
        viewModel.updatePassword("pass")

        viewModel.performManualLogin()

        val state = viewModel.uiState.value
        assertIs<LoginUiState.Error>(state)
        assertEquals(UiText.Raw("Invalid credentials"), state.message)
    }

    @Test
    fun `performManualLogin with Requires2FA shows Error message`() = runTest {
        authRepo.currentSession = null
        authRepo.loginDirectResult = AuthResult.Requires2FA(
            loginFlowUrl = "url",
            pollData = PollEndpoint(token = "t", endpoint = "e")
        )
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateUsername("user")
        viewModel.updatePassword("pass")

        viewModel.performManualLogin()

        val state = viewModel.uiState.value
        assertIs<LoginUiState.Error>(state)
        assertEquals(UiMessage.LOGIN_NEEDS_2FA.text(), state.message)
    }

    // MARK: - cancelPolling

    @Test
    fun `cancelPolling returns to Empty state`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.cancelPolling()

        assertIs<LoginUiState.Empty>(viewModel.uiState.value)
        assertFalse(viewModel.loginFormState.value.isPolling)
    }

    // MARK: - clearErrors

    @Test
    fun `clearErrors clears error state`() = runTest {
        authRepo.currentSession = null
        authRepo.loginDirectResult = AuthResult.Error(UiText.Raw("Some error"))
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateUsername("user")
        viewModel.updatePassword("pass")
        viewModel.performManualLogin()

        assertIs<LoginUiState.Error>(viewModel.uiState.value)

        viewModel.clearErrors()

        assertIs<LoginUiState.Empty>(viewModel.uiState.value)
        assertFalse(viewModel.loginFormState.value.urlError)
        assertEquals(null, viewModel.manualLoginState.value.usernameError)
        assertEquals(null, viewModel.manualLoginState.value.passwordError)
    }

    // MARK: - reloadSavedCredentials

    @Test
    fun `reloadSavedCredentials loads credentials and shows Empty`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        authRepo.savedCredentials = testCredentials(
            serverUrl = "https://reloaded.server.com",
            username = "reloadeduser",
            password = "reloadedpass",
            rememberCredentials = true
        )

        viewModel.reloadSavedCredentials()

        assertEquals("https://reloaded.server.com", viewModel.loginFormState.value.serverUrl)
        assertEquals("reloadeduser", viewModel.manualLoginState.value.username)
        assertIs<LoginUiState.Empty>(viewModel.uiState.value)
    }

    @Test
    fun `a remembered server without https carries its warning`() = runTest {
        authRepo.currentSession = null
        authRepo.savedCredentials = testCredentials(serverUrl = "http://cloud.example.com", rememberCredentials = true)

        val viewModel = createViewModel()

        assertTrue(viewModel.loginFormState.value.insecureConnectionWarning)
    }

    // MARK: - A server that answers from another address

    @Test
    fun `the browser sign-in goes on where the server has answered from`() = runTest {
        authRepo.currentSession = null
        authRepo.validateServerResult = authRepo.validAt("https://cloud.example.com")
        authRepo.startLoginFlowResult = AuthResult.Requires2FA(
            loginFlowUrl = "https://cloud.example.com/login",
            pollData = PollEndpoint(token = "t", endpoint = "http://cloud.example.com/poll")
        )
        authRepo.probeLoginEndpointResult = authRepo.validAt("https://cloud.example.com/poll")
        authRepo.pollLoginFlowResult = PollResponse("", "alice", "app-password")
        val viewModel = createViewModel()
        viewModel.updateServerUrl("http://cloud.example.com")
        assertTrue(viewModel.loginFormState.value.insecureConnectionWarning)

        viewModel.startLoginFlow()

        assertEquals("https://cloud.example.com", authRepo.startLoginFlowCalls.single())
        assertEquals("https://cloud.example.com/poll", authRepo.pollLoginFlowCalls.single().first)
        assertEquals("https://cloud.example.com", authRepo.saveSessionCalls.single().serverUrl)
        assertFalse(viewModel.loginFormState.value.insecureConnectionWarning, "it is encrypted after all")
    }

    @Test
    fun `the password is sent to the address the server has answered from`() = runTest {
        authRepo.currentSession = null
        authRepo.validateServerResult = authRepo.validAt("https://cloud.example.com")
        val viewModel = createViewModel()
        viewModel.updateServerUrl("http://cloud.example.com")
        viewModel.updateUsername("user")
        viewModel.updatePassword("secret")
        viewModel.updateRememberSession(true)

        viewModel.performManualLogin()

        assertEquals("https://cloud.example.com", authRepo.loginDirectCalls.single().first)
        assertEquals("https://cloud.example.com", authRepo.saveCredentialsCalls.single().serverUrl)
    }

    @Test
    fun `the warning about encryption stays if the server does not send to https`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()
        viewModel.updateServerUrl("http://cloud.example.com")

        viewModel.startLoginFlow()

        assertEquals("http://cloud.example.com", authRepo.startLoginFlowCalls.single())
        assertTrue(viewModel.loginFormState.value.insecureConnectionWarning)
    }

    @Test
    fun `if the sign-in continues where the phone cannot reach it does not speak of the browser`() = runTest {
        // The browser has not been opened yet.
        authRepo.currentSession = null
        authRepo.startLoginFlowResult = AuthResult.Requires2FA(
            loginFlowUrl = "https://nextcloud.lan/login",
            pollData = PollEndpoint(token = "t", endpoint = "https://nextcloud.lan/poll")
        )
        authRepo.probeLoginEndpointResult = ServerValidationResult.UnknownHost
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")

        viewModel.startLoginFlow()

        val message = assertIs<LoginUiState.Error>(viewModel.uiState.value).message
        val reason = UiMessage.LOGIN_ADDRESS_NOT_RESOLVED.text("https://nextcloud.lan/poll")
        assertEquals(UiMessage.LOGIN_CONTINUES_ELSEWHERE.text(reason), message)
    }

    // MARK: - Closing the browser window

    private fun viewModelWaitingForTheBrowser(): LoginViewModel {
        authRepo.currentSession = null
        authRepo.startLoginFlowResult = AuthResult.Requires2FA(
            loginFlowUrl = "https://cloud.example.com/login",
            pollData = PollEndpoint(token = "t", endpoint = "https://cloud.example.com/poll")
        )
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.startLoginFlow()
        return viewModel
    }

    @Test
    fun `closing the window right after authorising still signs in`() = runTest {
        val viewModel = viewModelWaitingForTheBrowser()
        authRepo.pollLoginFlowResult = PollResponse("https://cloud.example.com", "alice", "app-password")

        viewModel.dismissWebView()

        assertIs<LoginUiState.Success>(viewModel.uiState.value)
    }

    @Test
    fun `closing the window without authorising stops asking`() = runTest {
        val viewModel = viewModelWaitingForTheBrowser()
        viewModel.dismissWebView()
        val calls = authRepo.pollLoginFlowCalls.size

        advanceTimeBy(60_000)

        assertEquals(calls, authRepo.pollLoginFlowCalls.size)
        assertIs<LoginUiState.Empty>(viewModel.uiState.value)
    }

    @Test
    fun `the password does not stay in the form after signing in`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateUsername("user")
        viewModel.updatePassword("secret")

        viewModel.performManualLogin()

        assertIs<LoginUiState.Success>(viewModel.uiState.value)
        assertEquals("", viewModel.manualLoginState.value.password)
    }
}
