package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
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
        assertEquals(UiMessage.FOLDER_TITLE_EMPTY.text(), result.exceptionOrNull()?.uiText())
        assertEquals(0, repository.createFolderCalls.size)
    }

    @Test
    fun `createFolder with title too long returns failure`() = runTest {
        val longTitle = "a".repeat(256)

        val result = useCase.createFolder(account, title = longTitle)

        assertTrue(result.isFailure)
        assertEquals(UiMessage.FOLDER_TITLE_TOO_LONG.text(255), result.exceptionOrNull()?.uiText())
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
        assertEquals(UiMessage.FOLDER_TITLE_EMPTY.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `updateFolder with title too long returns failure`() = runTest {
        val result = useCase.updateFolder(account, folderId = 1, title = "a".repeat(256))

        assertTrue(result.isFailure)
        assertEquals(UiMessage.FOLDER_TITLE_TOO_LONG.text(255), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `updateFolder moving to itself returns failure`() = runTest {
        val result = useCase.updateFolder(account, folderId = 5, parentFolder = 5)

        assertTrue(result.isFailure)
        assertEquals(UiMessage.FOLDER_INTO_ITSELF.text(), result.exceptionOrNull()?.uiText())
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
        assertEquals(UiMessage.FOLDER_ROOT_NOT_DELETED.text(), result.exceptionOrNull()?.uiText())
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
        assertEquals(UiMessage.FOLDER_ROOT_NOT_MOVED.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `moveFolder to itself returns failure`() = runTest {
        val result = useCase.moveFolder(account, folderId = 3, newParentId = 3)

        assertTrue(result.isFailure)
        assertEquals(UiMessage.FOLDER_INTO_ITSELF.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `moveFolder into its own descendant returns failure`() = runTest {
        // 1 > 3 > 5 > 9
        val nested = testFolder(id = 3, children = listOf(testFolder(id = 5, children = listOf(testFolder(id = 9)))))
        repository.observeFoldersFlow = flowOf(listOf(testFolder(id = 1, children = listOf(nested))))

        val result = useCase.moveFolder(account, folderId = 3, newParentId = 9)

        assertTrue(result.isFailure)
        assertEquals(UiMessage.FOLDER_INTO_ITS_CHILD.text(), result.exceptionOrNull()?.uiText())
        assertEquals(0, repository.updateFolderCalls.size)
    }

    @Test
    fun `a folder can be moved without a connection`() = runTest {
        repository.getFolderHierarchyResult = Result.failure(RuntimeException("no network"))
        repository.observeFoldersFlow = flowOf(
            listOf(testFolder(id = 3, children = listOf(testFolder(id = 5))), testFolder(id = 7))
        )
        repository.updateFolderResult = Result.success(testFolder(id = 3))

        for (parent in listOf(-1, 7)) assertTrue(useCase.moveFolder(account, folderId = 3, newParentId = parent).isSuccess)

        assertEquals(2, repository.updateFolderCalls.size)
    }

    // MARK: - getFolderContents

    // MARK: - getFolderBookmarkCount

    // MARK: - getFolderHash

    @Test
    fun `getFolderHash delegates to repository`() = runTest {
        repository.getFolderHashResult = Result.success("hash123")

        val result = useCase.getFolderHash(account, folderId = 1)

        assertTrue(result.isSuccess)
        assertEquals("hash123", result.getOrNull())
    }

    @Test
    fun `the fingerprint includes description and tags - not only title and url`() = runTest {
        // The fingerprint decides whether a download is needed. With only `title,url`, editing the description
        // or the tags from the web does NOT move it, so the app would skip the download and Room would keep the
        // old data until someone touches the title. `target` is not valid: the server answers 400.
        useCase.getFolderHash(account, folderId = -1)

        assertEquals(
            listOf("title", "url", "description", "tags"),
            repository.lastHashFields
        )
    }
}
