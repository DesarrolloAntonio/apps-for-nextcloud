package com.desarrollodroide.nextcloudapps.domain.usecase.news

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SyncNewsUseCaseTest {

    private lateinit var repository: FakeNewsRepository
    private lateinit var useCase: SyncNewsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeNewsRepository()
        useCase = SyncNewsUseCase(repository)
    }

    // MARK: - performInitialSync

    @Test
    fun `performInitialSync delegates to repository`() = runTest {
        repository.performInitialSyncResult = Result.success(Unit)

        val result = useCase.performInitialSync(account)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.performInitialSyncCalls.size)
        assertEquals(account, repository.performInitialSyncCalls.first())
    }

    @Test
    fun `performInitialSync propagates failure`() = runTest {
        repository.performInitialSyncResult = Result.failure(RuntimeException("Connection refused"))

        val result = useCase.performInitialSync(account)

        assertTrue(result.isFailure)
        assertEquals("Connection refused", result.exceptionOrNull()?.message)
    }

    // MARK: - syncItems

    @Test
    fun `syncItems delegates account and lastModified to repository`() = runTest {
        repository.syncItemsResult = Result.success(Unit)

        val result = useCase.syncItems(account, lastModified = 1700000000L)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.syncItemsCalls.size)
        val call = repository.syncItemsCalls.first()
        assertEquals(account, call.first)
        assertEquals(1700000000L, call.second)
    }

    @Test
    fun `syncItems propagates failure`() = runTest {
        repository.syncItemsResult = Result.failure(RuntimeException("Timeout"))

        val result = useCase.syncItems(account, lastModified = 1700000000L)

        assertTrue(result.isFailure)
        assertEquals("Timeout", result.exceptionOrNull()?.message)
    }

    // MARK: - getVersion

    @Test
    fun `getVersion returns version from repository`() = runTest {
        repository.getVersionResult = Result.success("15.3.0")

        val result = useCase.getVersion(account)

        assertTrue(result.isSuccess)
        assertEquals("15.3.0", result.getOrNull())
        assertEquals(1, repository.getVersionCalls.size)
    }

    @Test
    fun `getVersion propagates failure`() = runTest {
        repository.getVersionResult = Result.failure(RuntimeException("404"))

        val result = useCase.getVersion(account)

        assertTrue(result.isFailure)
    }

    // MARK: - getStatus

    @Test
    fun `getStatus returns status from repository`() = runTest {
        val status = testNewsStatus(version = "15.3.0")
        repository.getStatusResult = Result.success(status)

        val result = useCase.getStatus(account)

        assertTrue(result.isSuccess)
        assertEquals("15.3.0", result.getOrNull()?.version)
        assertEquals(false, result.getOrNull()?.warnings?.improperlyConfiguredCron)
        assertEquals(1, repository.getStatusCalls.size)
    }

    @Test
    fun `getStatus returns warnings when present`() = runTest {
        val status = testNewsStatus(
            version = "15.3.0",
            improperlyConfiguredCron = true,
            incorrectDbCharset = true
        )
        repository.getStatusResult = Result.success(status)

        val result = useCase.getStatus(account)

        assertTrue(result.isSuccess)
        assertEquals(true, result.getOrNull()?.warnings?.improperlyConfiguredCron)
        assertEquals(true, result.getOrNull()?.warnings?.incorrectDbCharset)
    }

    @Test
    fun `getStatus propagates failure`() = runTest {
        repository.getStatusResult = Result.failure(RuntimeException("Service unavailable"))

        val result = useCase.getStatus(account)

        assertTrue(result.isFailure)
        assertEquals("Service unavailable", result.exceptionOrNull()?.message)
    }
}
