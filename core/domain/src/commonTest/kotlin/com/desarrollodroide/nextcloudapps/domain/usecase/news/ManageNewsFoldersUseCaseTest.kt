package com.desarrollodroide.nextcloudapps.domain.usecase.news

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageNewsFoldersUseCaseTest {

    private lateinit var repository: FakeNewsRepository
    private lateinit var useCase: ManageNewsFoldersUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeNewsRepository()
        useCase = ManageNewsFoldersUseCase(repository)
    }

    // MARK: - getFolders

    @Test
    fun `getFolders returns folders from repository`() = runTest {
        val folders = listOf(testNewsFolder(id = 1, name = "Tech"), testNewsFolder(id = 2, name = "Science"))
        repository.getFoldersResult = Result.success(folders)

        val result = useCase.getFolders(account)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
        assertEquals("Tech", result.getOrNull()?.first()?.name)
        assertEquals(1, repository.getFoldersCalls.size)
    }

    @Test
    fun `getFolders propagates failure`() = runTest {
        repository.getFoldersResult = Result.failure(RuntimeException("404 Not Found"))

        val result = useCase.getFolders(account)

        assertTrue(result.isFailure)
        assertEquals("404 Not Found", result.exceptionOrNull()?.message)
    }

    // MARK: - createFolder

    @Test
    fun `createFolder delegates name to repository`() = runTest {
        val folder = testNewsFolder(id = 10, name = "New Folder")
        repository.createFolderResult = Result.success(folder)

        val result = useCase.createFolder(account, name = "New Folder")

        assertTrue(result.isSuccess)
        assertEquals("New Folder", result.getOrNull()?.name)
        assertEquals("New Folder", repository.createFolderCalls.first().second)
    }

    @Test
    fun `createFolder propagates failure`() = runTest {
        repository.createFolderResult = Result.failure(RuntimeException("Already exists"))

        val result = useCase.createFolder(account, name = "Duplicate")

        assertTrue(result.isFailure)
    }

    // MARK: - deleteFolder

    @Test
    fun `deleteFolder delegates folderId to repository`() = runTest {
        repository.deleteFolderResult = Result.success(Unit)

        val result = useCase.deleteFolder(account, folderId = 5L)

        assertTrue(result.isSuccess)
        assertEquals(5L, repository.deleteFolderCalls.first().second)
    }

    @Test
    fun `deleteFolder propagates failure`() = runTest {
        repository.deleteFolderResult = Result.failure(RuntimeException("Not found"))

        val result = useCase.deleteFolder(account, folderId = 99L)

        assertTrue(result.isFailure)
    }

    // MARK: - renameFolder

    @Test
    fun `renameFolder delegates folderId and name to repository`() = runTest {
        repository.renameFolderResult = Result.success(Unit)

        val result = useCase.renameFolder(account, folderId = 5L, name = "Renamed")

        assertTrue(result.isSuccess)
        val call = repository.renameFolderCalls.first()
        assertEquals(5L, call.second)
        assertEquals("Renamed", call.third)
    }

    @Test
    fun `renameFolder propagates failure`() = runTest {
        repository.renameFolderResult = Result.failure(RuntimeException("Conflict"))

        val result = useCase.renameFolder(account, folderId = 5L, name = "Duplicate Name")

        assertTrue(result.isFailure)
    }

    // MARK: - markFolderRead

    @Test
    fun `markFolderRead delegates folderId and newestItemId to repository`() = runTest {
        repository.markFolderReadResult = Result.success(Unit)

        val result = useCase.markFolderRead(account, folderId = 5L, newestItemId = 1000L)

        assertTrue(result.isSuccess)
        val call = repository.markFolderReadCalls.first()
        assertEquals(5L, call.second)
        assertEquals(1000L, call.third)
    }

    @Test
    fun `markFolderRead propagates failure`() = runTest {
        repository.markFolderReadResult = Result.failure(RuntimeException("Server error"))

        val result = useCase.markFolderRead(account, folderId = 5L, newestItemId = 1000L)

        assertTrue(result.isFailure)
    }

    // MARK: - observeFolders

    @Test
    fun `observeFolders returns repository flow`() = runTest {
        val folders = listOf(testNewsFolder(id = 1), testNewsFolder(id = 2))
        repository.observeFoldersFlow = flowOf(folders)

        val result = useCase.observeFolders(account).first()

        assertEquals(2, result.size)
    }

    @Test
    fun `observeFolders emits empty list when no folders`() = runTest {
        repository.observeFoldersFlow = flowOf(emptyList())

        val result = useCase.observeFolders(account).first()

        assertTrue(result.isEmpty())
    }
}
