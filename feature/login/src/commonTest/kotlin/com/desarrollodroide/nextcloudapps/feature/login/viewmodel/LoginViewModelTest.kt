package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

import kotlinx.coroutines.test.advanceTimeBy
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.LoginUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.PollEndpoint
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: MinimalFakeBoardRepository
    private lateinit var newsRepo: MinimalFakeNewsRepository
    private lateinit var loginUseCase: LoginUseCase
    private lateinit var sessionUseCase: SessionUseCase

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository()
        boardRepo = MinimalFakeBoardRepository()
        newsRepo = MinimalFakeNewsRepository()
        loginUseCase = LoginUseCase(authRepo)
        sessionUseCase = SessionUseCase(authRepo, boardRepo, newsRepo, clearWebViewCookies = {})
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
    fun `init with valid session shows Success state`() = runTest {
        val account = testAccount(username = "saveduser", displayName = "Saved User")
        authRepo.currentSession = account
        authRepo.validateSessionResult = true

        val viewModel = createViewModel()

        val state = viewModel.uiState.value
        assertIs<LoginUiState.Success>(state)
        assertEquals("saveduser", state.userDetails.username)
        assertEquals("Saved User", state.userDetails.displayName)
    }

    @Test
    fun `init with invalid session clears and shows Empty`() = runTest {
        authRepo.currentSession = testAccount()
        authRepo.validateSessionResult = false

        val viewModel = createViewModel()

        assertIs<LoginUiState.Empty>(viewModel.uiState.value)
        assertEquals(1, authRepo.clearPersistedSessionCalls.size)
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
        // Without a network, `loginDirect` only knows "it is not a server" and the app said "Not a
        // valid Nextcloud server" (seen on the emulator in airplane mode).
        authRepo.currentSession = null
        authRepo.validateServerResult = ServerValidationResult.UnknownHost
        authRepo.loginDirectResult = AuthResult.Error("Not a valid Nextcloud server")
        val viewModel = createViewModel()

        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateManualUsername("user")
        viewModel.updateManualPassword("secret")
        viewModel.performManualLogin()

        val state = assertIs<LoginUiState.Error>(viewModel.uiState.value)
        assertTrue("network" in state.message, "it must talk about the network: \"${state.message}\"")
        assertFalse("Not a valid" in state.message)
    }

    // ── If the session is not saved, the login is not declared successful ──

    @Test
    fun `if the session cannot be saved the login is not accepted`() = runTest {
        // The secure store can fail. The repository used to swallow it and the flow carried on as
        // if nothing happened: "welcome", the main screen, and everything inside failing for no
        // visible reason.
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
        // "Remember me" remembers server and username, NEVER the password. Asserting the opposite
        // would enshrine the bug: the user's PRIMARY password living on the device just to save
        // them typing it.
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
        // `startLoginFlow` pre-validates via `validateServer`; the old boolean
        // `verifyServerResult` no longer gates the flow. Use a concrete failure case from the structured
        // validator so the Error branch runs.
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

        val state = viewModel.uiState.value
        assertIs<LoginUiState.Success>(state)
        assertEquals("flowuser", state.userDetails.username)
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
        authRepo.startLoginFlowResult = AuthResult.Error("Server error")
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")

        viewModel.startLoginFlow()

        val state = viewModel.uiState.value
        assertIs<LoginUiState.Error>(state)
        assertEquals("Server error", state.message)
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
        assertEquals("Username is required", viewModel.manualLoginState.value.usernameError)
        assertEquals("Password is required", viewModel.manualLoginState.value.passwordError)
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
        authRepo.loginDirectResult = AuthResult.Error("Invalid credentials")
        val viewModel = createViewModel()
        viewModel.updateServerUrl("https://cloud.example.com")
        viewModel.updateUsername("user")
        viewModel.updatePassword("pass")

        viewModel.performManualLogin()

        val state = viewModel.uiState.value
        assertIs<LoginUiState.Error>(state)
        assertEquals("Invalid credentials", state.message)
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
        assertTrue(state.message.contains("2FA"))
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
        authRepo.loginDirectResult = AuthResult.Error("Some error")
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
