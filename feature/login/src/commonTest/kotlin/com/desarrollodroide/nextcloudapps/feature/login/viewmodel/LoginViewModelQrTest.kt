package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.LoginUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginUiState
import com.desarrollodroide.nextcloudapps.model.OneTimeCodeAlreadyUsedException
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
import kotlin.test.assertTrue

/**
 * QR login. The parser is tested separately (`NextcloudLoginLinkTest`); here we check what the
 * ViewModel does with the result: a good QR really signs in and a bad one does NOT reach the
 * network.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelQrTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var loginUseCase: LoginUseCase
    private lateinit var sessionUseCase: SessionUseCase

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository()
        loginUseCase = LoginUseCase(authRepo)
        sessionUseCase = SessionUseCase(authRepo, MinimalFakeBoardRepository(), MinimalFakeNewsRepository(), clearWebViewCookies = {})
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = LoginViewModel(loginUseCase, sessionUseCase)

    @Test
    fun `a valid QR signs in and stores the session`() = runTest {
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:alice&password:abcde-12345&server:https://cloud.example.com"
        )

        assertIs<LoginUiState.Success>(viewModel.uiState.value)
        val saved = authRepo.saveSessionCalls.single()
        assertEquals("alice", saved.username)
        assertEquals("https://cloud.example.com", saved.serverUrl)
    }

    @Test
    fun `a code with http signs in over https if the server sends there`() = runTest {
        authRepo.validateServerResult = authRepo.validAt("https://cloud.example.com")
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink("nc://onetime-login/user:alice&password:abc&server:http://cloud.example.com")

        assertEquals("https://cloud.example.com", authRepo.exchangeOneTimeCalls.single().first)
        assertEquals("https://cloud.example.com", authRepo.saveSessionCalls.single().serverUrl)
    }

    @Test
    fun `the password of an nc login is used as is and NOT exchanged`() = runTest {
        // An `nc://login/` already carries an app password. Passing it through `getapppassword`, as the manual login
        // does, would return 403 "you are already using an app password".
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:alice&password:ALREADY-AN-APP-PASSWORD&server:https://cloud.example.com"
        )

        assertTrue(authRepo.loginDirectCalls.isEmpty(), "the QR must not go through getapppassword")
        assertTrue(
            authRepo.exchangeOneTimeCalls.isEmpty(),
            "an nc://login is NOT exchanged: it is already the real one"
        )
        assertEquals("ALREADY-AN-APP-PASSWORD", authRepo.createAccountCalls.single().appPassword)
        assertEquals("ALREADY-AN-APP-PASSWORD", authRepo.saveSessionCalls.single().appPassword)
        assertFalse(authRepo.saveSessionCalls.single().ownsAppPassword, "the user created it, and may have it elsewhere")
    }

    @Test
    fun `a onetime-login is exchanged first and sign-in uses the new password`() = runTest {
        // The `password` of an `nc://onetime-login/` is NOT an app password: it is a one-time token that is only good
        // for `GET /ocs/v2.php/core/getapppassword-onetime`. Used directly, EVERY request would be rejected.
        authRepo.exchangeOneTimeResult = Result.success("THE-PERMANENT-ONE")
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://onetime-login/user:Marta&password:THE-ONE-TIME-ONE&server:https://cloud.example.ts.net:8086"
        )

        assertEquals(
            Triple("https://cloud.example.ts.net:8086", "Marta", "THE-ONE-TIME-ONE"),
            authRepo.exchangeOneTimeCalls.single(),
            "the token must be exchanged first"
        )
        // And what is stored is the PERMANENT one, not the QR one.
        assertEquals("THE-PERMANENT-ONE", authRepo.saveSessionCalls.single().appPassword)
        assertTrue(authRepo.saveSessionCalls.single().ownsAppPassword)
        assertIs<LoginUiState.Success>(viewModel.uiState.value)
    }

    @Test
    fun `a spent onetime-login says so without leaving a half-open session`() = runTest {
        authRepo.exchangeOneTimeResult = Result.failure(OneTimeCodeAlreadyUsedException())
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://onetime-login/user:Marta&password:SPENT&server:https://cloud.example.com"
        )

        val error = assertIs<LoginUiState.Error>(viewModel.uiState.value)
        assertTrue(
            error.message.contains("already been used", ignoreCase = true),
            "the message must point at the code: ${error.message}"
        )
        assertTrue(authRepo.saveSessionCalls.isEmpty(), "nothing can have been saved")
        assertTrue(authRepo.createAccountCalls.isEmpty(), "nor can an account have been built")
    }

    @Test
    fun `a used or revoked QR does not get you into the app`() = runTest {
        // `createAccountFromPollResponse` checks NOTHING: if the server rejects the credentials it
        // swallows the failure and returns an account anyway. Without checking it, you
        // would get in "fine" and everything inside would fail without explanation.
        authRepo.isAcceptedResult = false
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:alice&password:ALREADY-REVOKED&server:https://cloud.example.com"
        )

        val error = assertIs<LoginUiState.Error>(viewModel.uiState.value)
        assertTrue(
            error.message.contains("already been used", ignoreCase = true),
            "the message must point at the code, not the account: ${error.message}"
        )
        assertTrue(authRepo.saveSessionCalls.isEmpty(), "the bad session must not be stored")
    }

    @Test
    fun `the server and user from the QR stay in the form`() = runTest {
        // If the login fails, the user has to see which account it was in order to fix it by
        // hand; scanning blindly again tells them nothing.
        authRepo.isAcceptedResult = false
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:alice&password:revoked&server:https://cloud.example.com"
        )

        assertEquals("https://cloud.example.com", viewModel.loginFormState.value.serverUrl)
        assertEquals("alice", viewModel.manualLoginState.value.username)
        assertIs<LoginUiState.Error>(viewModel.uiState.value)
    }

    @Test
    fun `the scanned password is not copied into the form`() = runTest {
        // `LoginFormState` ends up in the logs when something goes wrong, and the password field
        // is drawn on screen. The QR password is used and thrown away.
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:alice&password:MUST-NOT-STAY&server:https://cloud.example.com"
        )

        assertEquals("", viewModel.manualLoginState.value.password)
    }

    @Test
    fun `a QR that is not from Nextcloud does not even touch the network`() = runTest {
        val viewModel = createViewModel()

        // A wifi QR, like the ones people stick on the fridge.
        viewModel.loginWithScannedLink("WIFI:S:MyNet;T:WPA;P:1234;;")

        assertTrue(authRepo.createAccountCalls.isEmpty(), "the server must not be called with this")
        val error = assertIs<LoginUiState.Error>(viewModel.uiState.value)
        assertTrue(
            error.message.contains("app password", ignoreCase = true),
            "the message must say where to get the right code: ${error.message}"
        )
    }

    @Test
    fun `a broken Nextcloud link is told apart from one that is not from Nextcloud`() = runTest {
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink("nc://login/user:alice&server:https://cloud.example.com")

        assertTrue(authRepo.createAccountCalls.isEmpty())
        val error = assertIs<LoginUiState.Error>(viewModel.uiState.value)
        assertTrue(
            error.message.contains("incomplete", ignoreCase = true),
            "here the QR is from Nextcloud, so the message cannot be the same: ${error.message}"
        )
    }

    @Test
    fun `a server with javascript in the QR does not reach the network layer`() = runTest {
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink("nc://login/user:a&password:b&server:javascript:alert(1)")

        assertTrue(authRepo.createAccountCalls.isEmpty())
        assertIs<LoginUiState.Error>(viewModel.uiState.value)
    }

    @Test
    fun `if the session cannot be saved it is not reported as signed in`() = runTest {
        // Same rule through the QR door: without a saved session, everything inside fails.
        authRepo.saveSessionResult = Result.failure(IllegalStateException("disk full"))
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:alice&password:abcde&server:https://cloud.example.com"
        )

        assertIs<LoginUiState.Error>(viewModel.uiState.value)
    }

    @Test
    fun `remember session stores server and user but never the password`() = runTest {
        val viewModel = createViewModel()
        viewModel.updateRememberSession(true)

        viewModel.loginWithScannedLink(
            "nc://login/user:alice&password:SECRET&server:https://cloud.example.com"
        )

        val saved = authRepo.saveCredentialsCalls.single()
        assertEquals("alice", saved.username)
        assertEquals("https://cloud.example.com", saved.serverUrl)
        assertEquals("", saved.password, "the password is never stored")
    }

    @Test
    fun `without remember session nothing from the QR is stored`() = runTest {
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:alice&password:abcde&server:https://cloud.example.com"
        )

        assertTrue(authRepo.saveCredentialsCalls.isEmpty())
    }
}
