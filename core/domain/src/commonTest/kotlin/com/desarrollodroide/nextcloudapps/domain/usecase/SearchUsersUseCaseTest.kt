package com.desarrollodroide.nextcloudapps.domain.usecase

import com.desarrollodroide.nextcloudapps.domain.repository.UserRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.User
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// =============================================================================
// Test helpers
// =============================================================================

private fun testAccount() = NextcloudAccount(
    id = "test-account",
    serverUrl = "https://cloud.example.com",
    username = "testuser",
    appPassword = "app-password-123"
)

private fun testUser(
    id: String = "user1",
    username: String = "user1",
    displayName: String = "User One"
) = User(
    id = id,
    username = username,
    displayName = displayName
)

private class FakeUserRepository : UserRepository {
    var searchUsersResult: Result<List<User>> = Result.success(emptyList())
    val searchUsersCalls = mutableListOf<Triple<NextcloudAccount, String, Int>>()

    override suspend fun searchUsers(
        account: NextcloudAccount,
        query: String,
        limit: Int
    ): Result<List<User>> {
        searchUsersCalls.add(Triple(account, query, limit))
        return searchUsersResult
    }
}

// =============================================================================
// Tests
// =============================================================================

@OptIn(ExperimentalCoroutinesApi::class)
class SearchUsersUseCaseTest {

    private lateinit var repository: FakeUserRepository
    private lateinit var useCase: SearchUsersUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeUserRepository()
        useCase = SearchUsersUseCase(repository)
    }

    @Test
    fun `invoke with valid query calls repository`() = runTest {
        val users = listOf(testUser(id = "alice"), testUser(id = "bob"))
        repository.searchUsersResult = Result.success(users)

        val result = useCase(account, query = "al")

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
        assertEquals(1, repository.searchUsersCalls.size)
    }

    @Test
    fun `invoke trims query before passing to repository`() = runTest {
        repository.searchUsersResult = Result.success(emptyList())

        useCase(account, query = "  alice  ")

        val call = repository.searchUsersCalls.first()
        assertEquals("alice", call.second)
    }

    @Test
    fun `invoke passes custom limit to repository`() = runTest {
        repository.searchUsersResult = Result.success(emptyList())

        useCase(account, query = "alice", limit = 25)

        val call = repository.searchUsersCalls.first()
        assertEquals(25, call.third)
    }

    @Test
    fun `invoke with blank query returns empty list`() = runTest {
        val result = useCase(account, query = "")

        assertTrue(result.isSuccess)
        assertEquals(0, result.getOrNull()?.size)
        assertEquals(0, repository.searchUsersCalls.size)
    }

    @Test
    fun `invoke with query shorter than 2 chars returns empty list`() = runTest {
        val result = useCase(account, query = "a")

        assertTrue(result.isSuccess)
        assertEquals(0, result.getOrNull()?.size)
        assertEquals(0, repository.searchUsersCalls.size)
    }

    @Test
    fun `invoke propagates repository failure`() = runTest {
        repository.searchUsersResult = Result.failure(RuntimeException("Network error"))

        val result = useCase(account, query = "alice")

        assertTrue(result.isFailure)
        assertEquals("Network error", result.exceptionOrNull()?.message)
    }

    @Test
    fun `invoke with default limit uses 10`() = runTest {
        repository.searchUsersResult = Result.success(emptyList())

        useCase(account, query = "test")

        val call = repository.searchUsersCalls.first()
        assertEquals(10, call.third)
    }
}
