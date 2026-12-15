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

    // MARK: - getVersion

    // MARK: - getStatus
}
