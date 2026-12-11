package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageFoldersUseCaseTest {

    private lateinit var repository: FakeBookmarksRepository
    private lateinit var useCase: ManageFoldersUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeBookmarksRepository()
        useCase = ManageFoldersUseCase(repository)
    }

    // MARK: - getFolderHierarchy

    @Test
    fun `getFolderHierarchy delegates to repository`() = runTest {
        val folders = listOf(testFolder(id = 1), testFolder(id = 2))
        repository.getFolderHierarchyResult = Result.success(folders)

        val result = useCase.getFolderHierarchy(account)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
    }

    // MARK: - observeFolders

    @Test
    fun `observeFolders returns flow from repository`() = runTest {
        val folders = listOf(testFolder(id = 1))
        repository.observeFoldersFlow = flowOf(folders)

        val result = useCase.observeFolders(account).first()

        assertEquals(1, result.size)
    }

    // MARK: - getFolder

    @Test
    fun `getFolder delegates to repository`() = runTest {
        repository.getFolderResult = Result.success(testFolder(id = 5))

        val result = useCase.getFolder(account, folderId = 5)

        assertTrue(result.isSuccess)
        assertEquals(5, result.getOrNull()?.id)
    }

    // MARK: - createFolder

    @Test
    fun `createFolder with valid title calls repository`() = runTest {
        repository.createFolderResult = Result.success(testFolder(title = "New Folder"))

        val result = useCase.createFolder(account, title = "New Folder")

        assertTrue(result.isSuccess)
        assertEquals(1, repository.createFolderCalls.size)
    }

    @Test
    fun `createFolder with blank title returns failure`() = runTest {
        val result = useCase.createFolder(account, title = "")

        assertTrue(result.isFailure)
        assertEquals("Folder title cannot be empty", result.exceptionOrNull()?.message)
        assertEquals(0, repository.createFolderCalls.size)
    }

    @Test
    fun `createFolder with title too long returns failure`() = runTest {
        val longTitle = "a".repeat(256)

        val result = useCase.createFolder(account, title = longTitle)

        assertTrue(result.isFailure)
        assertEquals("Folder title cannot exceed 255 characters", result.exceptionOrNull()?.message)
    }

    // MARK: - updateFolder

    @Test
    fun `updateFolder with valid title calls repository`() = runTest {
        repository.updateFolderResult = Result.success(testFolder(title = "Renamed"))

        val result = useCase.updateFolder(account, folderId = 1, title = "Renamed")

        assertTrue(result.isSuccess)
        assertEquals(1, repository.updateFolderCalls.size)
    }

    @Test
    fun `updateFolder with blank title returns failure`() = runTest {
        val result = useCase.updateFolder(account, folderId = 1, title = "")

        assertTrue(result.isFailure)
        assertEquals("Folder title cannot be empty", result.exceptionOrNull()?.message)
    }

    @Test
    fun `updateFolder with title too long returns failure`() = runTest {
        val result = useCase.updateFolder(account, folderId = 1, title = "a".repeat(256))

        assertTrue(result.isFailure)
        assertEquals("Folder title cannot exceed 255 characters", result.exceptionOrNull()?.message)
    }

    @Test
    fun `updateFolder moving to itself returns failure`() = runTest {
        val result = useCase.updateFolder(account, folderId = 5, parentFolder = 5)

        assertTrue(result.isFailure)
        assertEquals("Cannot move folder to itself", result.exceptionOrNull()?.message)
    }

    // MARK: - deleteFolder

    @Test
    fun `deleteFolder calls repository`() = runTest {
        val result = useCase.deleteFolder(account, folderId = 3)

        assertTrue(result.isSuccess)
        assertEquals(3, repository.deleteFolderCalls.first().second)
    }

    @Test
    fun `deleteFolder root folder returns failure`() = runTest {
        val result = useCase.deleteFolder(account, folderId = -1)

        assertTrue(result.isFailure)
        assertEquals("Cannot delete root folder", result.exceptionOrNull()?.message)
        assertEquals(0, repository.deleteFolderCalls.size)
    }

    // MARK: - moveFolder

    @Test
    fun `moveFolder with valid params calls updateFolder`() = runTest {
        repository.updateFolderResult = Result.success(testFolder(id = 3, parentFolder = 7))

        val result = useCase.moveFolder(account, folderId = 3, newParentId = 7)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.updateFolderCalls.size)
    }

    @Test
    fun `moveFolder root folder returns failure`() = runTest {
        val result = useCase.moveFolder(account, folderId = -1, newParentId = 5)

        assertTrue(result.isFailure)
        assertEquals("Cannot move root folder", result.exceptionOrNull()?.message)
    }

    @Test
    fun `moveFolder to itself returns failure`() = runTest {
        val result = useCase.moveFolder(account, folderId = 3, newParentId = 3)

        assertTrue(result.isFailure)
        assertEquals("Cannot move folder to itself", result.exceptionOrNull()?.message)
    }

    @Test
    fun `moveFolder into its own descendant returns failure`() = runTest {
        // folder 3's subtree (via getFolderHierarchy(root = 3)) contains folder 9, nested under 5
        repository.getFolderHierarchyResult = Result.success(
            listOf(testFolder(id = 5, children = listOf(testFolder(id = 9))))
        )

        val result = useCase.moveFolder(account, folderId = 3, newParentId = 9)

        assertTrue(result.isFailure)
        assertEquals("Cannot move a folder into its own descendant", result.exceptionOrNull()?.message)
        assertEquals(0, repository.updateFolderCalls.size)
    }

    @Test
    fun `moveFolder to root skips the descendant check`() = runTest {
        // Moving to root (-1) must not query the hierarchy at all: even a failing
        // hierarchy result should not block the move.
        repository.getFolderHierarchyResult = Result.failure(RuntimeException("should not be called"))
        repository.updateFolderResult = Result.success(testFolder(id = 3, parentFolder = -1))

        val result = useCase.moveFolder(account, folderId = 3, newParentId = -1)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.updateFolderCalls.size)
    }

    // MARK: - getFolderContents

    @Test
    fun `getFolderContents delegates to repository`() = runTest {
        val result = useCase.getFolderContents(account, folderId = 1)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.getFolderContentsCalls.size)
    }

    // MARK: - getFolderBookmarkCount

    @Test
    fun `getFolderBookmarkCount delegates to repository`() = runTest {
        repository.getFolderBookmarkCountResult = Result.success(42)

        val result = useCase.getFolderBookmarkCount(account, folderId = 1)

        assertTrue(result.isSuccess)
        assertEquals(42, result.getOrNull())
    }

    // MARK: - getFolderHash

    @Test
    fun `getFolderHash delegates to repository`() = runTest {
        repository.getFolderHashResult = Result.success("hash123")

        val result = useCase.getFolderHash(account, folderId = 1)

        assertTrue(result.isSuccess)
        assertEquals("hash123", result.getOrNull())
    }

    @Test
    fun `la huella incluye descripcion y etiquetas - no solo titulo y url`() = runTest {
        // QA-A3-07. La huella decide si hace falta descargar. Con sólo `title,url`, editar la
        // descripción o las etiquetas desde la web NO la movía —comprobado contra el NAS el
        // 2026-09-12— y la app se saltaba la descarga: Room se quedaba con lo viejo hasta que
        // alguien tocara el título. `target` no vale: el servidor contesta 400.
        useCase.getFolderHash(account, folderId = -1)

        assertEquals(
            listOf("title", "url", "description", "tags"),
            repository.camposDelUltimoHash
        )
    }
}
