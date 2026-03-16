package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.PollResponse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LoginUseCaseTest {

    private lateinit var authRepository: FakeAuthRepository
    private lateinit var useCase: LoginUseCase

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        useCase = LoginUseCase(authRepository)
    }

    // MARK: - loginDirect

    @Test
    fun `loginDirect with valid credentials calls repository`() = runTest {
        val account = testAccount()
        authRepository.loginDirectResult = AuthResult.Success(account)

        val result = useCase.loginDirect("https://cloud.example.com", "user", "pass")

        assertTrue(result is AuthResult.Success)
        assertEquals(1, authRepository.loginDirectCalls.size)
    }

    @Test
    fun `loginDirect normalizes server url`() = runTest {
        authRepository.loginDirectResult = AuthResult.Success(testAccount())

        useCase.loginDirect("cloud.example.com/", "user", "pass")

        val call = authRepository.loginDirectCalls.first()
        // Should normalize the URL (add https, remove trailing slash)
        assertTrue(call.first.startsWith("https://"))
        assertFalse(call.first.endsWith("/"))
    }

    @Test
    fun `loginDirect with blank server url returns error`() = runTest {
        val result = useCase.loginDirect("", "user", "pass")

        assertTrue(result is AuthResult.Error)
        assertEquals("Server URL is required", (result as AuthResult.Error).message)
        assertEquals(0, authRepository.loginDirectCalls.size)
    }

    @Test
    fun `loginDirect with blank username returns error`() = runTest {
        val result = useCase.loginDirect("https://cloud.example.com", "", "pass")

        assertTrue(result is AuthResult.Error)
        assertEquals("Username is required", (result as AuthResult.Error).message)
    }

    @Test
    fun `loginDirect with blank password returns error`() = runTest {
        val result = useCase.loginDirect("https://cloud.example.com", "user", "")

        assertTrue(result is AuthResult.Error)
        assertEquals("Password is required", (result as AuthResult.Error).message)
    }

    // MARK: - startLoginFlow

    @Test
    fun `startLoginFlow with valid url calls repository`() = runTest {
        authRepository.startLoginFlowResult = AuthResult.Success(testAccount())

        val result = useCase.startLoginFlow("https://cloud.example.com")

        assertTrue(result is AuthResult.Success)
        assertEquals(1, authRepository.startLoginFlowCalls.size)
    }

    @Test
    fun `startLoginFlow with blank url returns error`() = runTest {
        val result = useCase.startLoginFlow("")

        assertTrue(result is AuthResult.Error)
        assertEquals("Server URL is required", (result as AuthResult.Error).message)
    }

    // MARK: - pollLoginFlow

    @Test
    fun `pollLoginFlow delegates to repository`() = runTest {
        val pollResponse = PollResponse(
            server = "https://cloud.example.com",
            loginName = "user",
            appPassword = "app-pass"
        )
        authRepository.pollLoginFlowResult = pollResponse

        val result = useCase.pollLoginFlow("https://cloud.example.com/poll", "token123")

        assertEquals(pollResponse, result)
        assertEquals(1, authRepository.pollLoginFlowCalls.size)
    }

    @Test
    fun `pollLoginFlow returns null when not ready`() = runTest {
        authRepository.pollLoginFlowResult = null

        val result = useCase.pollLoginFlow("endpoint", "token")

        assertNull(result)
    }

    // MARK: - completeLoginFlow

    @Test
    fun `completeLoginFlow returns success with account`() = runTest {
        val account = testAccount(username = "flowuser")
        authRepository.createAccountResult = account
        val pollResponse = PollResponse(
            server = "https://cloud.example.com",
            loginName = "flowuser",
            appPassword = "app-pass"
        )

        val result = useCase.completeLoginFlow(pollResponse, "https://cloud.example.com")

        assertTrue(result is AuthResult.Success)
        assertEquals("flowuser", (result as AuthResult.Success).account.username)
    }

    // MARK: - verifyServer

    @Test
    fun `verifyServer with valid server returns true`() = runTest {
        authRepository.verifyServerResult = true

        val result = useCase.verifyServer("https://cloud.example.com")

        assertTrue(result)
    }

    @Test
    fun `verifyServer with blank url returns false`() = runTest {
        val result = useCase.verifyServer("")

        assertFalse(result)
        assertEquals(0, authRepository.verifyServerCalls.size)
    }

    @Test
    fun `verifyServer with invalid server returns false`() = runTest {
        authRepository.verifyServerResult = false

        val result = useCase.verifyServer("https://not-nextcloud.com")

        assertFalse(result)
    }

    // MARK: - saveSession / saveCredentials / clearSavedCredentials

    @Test
    fun `saveSession delegates to repository`() = runTest {
        val account = testAccount()

        useCase.saveSession(account)

        assertEquals(1, authRepository.saveSessionCalls.size)
        assertEquals(account, authRepository.saveSessionCalls.first())
    }

    @Test
    fun `saveCredentials delegates to repository`() = runTest {
        val credentials = testCredentials()

        useCase.saveCredentials(credentials)

        assertEquals(1, authRepository.saveCredentialsCalls.size)
    }

    @Test
    fun `clearSavedCredentials delegates to repository`() = runTest {
        useCase.clearSavedCredentials()

        assertEquals(1, authRepository.clearSavedCredentialsCalls.size)
    }
}
