package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageSharesUseCaseTest {

    private lateinit var repository: FakeBookmarksRepository
    private lateinit var useCase: ManageSharesUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeBookmarksRepository()
        useCase = ManageSharesUseCase(repository)
    }

    // MARK: - getFolderShares

    @Test
    fun `getFolderShares delegates to repository`() = runTest {
        val shares = listOf(testShare(id = 1), testShare(id = 2))
        repository.getFolderSharesResult = Result.success(shares)

        val result = useCase.getFolderShares(account, folderId = 1)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
    }

    // MARK: - shareWithUser

    @Test
    fun `shareWithUser with valid username calls repository`() = runTest {
        val share = testShare(participant = "alice")
        repository.createShareResult = Result.success(share)

        val result = useCase.shareWithUser(account, folderId = 1, username = "alice")

        assertTrue(result.isSuccess)
        assertEquals(1, repository.createShareCalls.size)
    }

    @Test
    fun `shareWithUser with blank username returns failure`() = runTest {
        val result = useCase.shareWithUser(account, folderId = 1, username = "")

        assertTrue(result.isFailure)
        assertEquals(UiMessage.FOLDER_SHARE_USER_EMPTY.text(), result.exceptionOrNull()?.uiText())
        assertEquals(0, repository.createShareCalls.size)
    }

    // MARK: - shareWithGroup

    // MARK: - updateSharePermissions

    @Test
    fun `updateSharePermissions delegates to repository`() = runTest {
        val updated = testShare(canWrite = true, canShare = true)
        repository.updateShareResult = Result.success(updated)

        val result = useCase.updateSharePermissions(
            account, shareId = 1, canWrite = true, canShare = true
        )

        assertTrue(result.isSuccess)
        assertEquals(1, repository.updateShareCalls.size)
    }

    // MARK: - deleteShare

    @Test
    fun `deleteShare delegates to repository`() = runTest {
        val result = useCase.deleteShare(account, shareId = 5)

        assertTrue(result.isSuccess)
        assertEquals(5, repository.deleteShareCalls.first().second)
    }

    // MARK: - getPublicLink

    @Test
    fun `getPublicLink with existing token returns public url`() = runTest {
        repository.getFolderPublicTokenResult = Result.success("abc123")

        val result = useCase.getPublicLink(account, folderId = 1)

        assertTrue(result.isSuccess)
        assertTrue(result.getOrNull()!!.contains("abc123"))
        assertTrue(result.getOrNull()!!.contains("/public/"))
    }

    @Test
    fun `getPublicLink NEVER creates a link when the read fails`() = runTest {
        // A network hiccup when opening the share dialog must not publish the folder.
        repository.getFolderPublicTokenResult = Result.failure(RuntimeException("Not found"))
        repository.createFolderPublicTokenResult = Result.success("new-token")

        val result = useCase.getPublicLink(account, folderId = 1)

        assertTrue(result.isFailure, "getPublicLink invented a success when the read failed")
        assertTrue(
            repository.createFolderPublicTokenCalls.isEmpty(),
            "getPublicLink PUBLISHED the folder when reading the token failed"
        )
    }

    @Test
    fun `getPublicLink does not create a link on a transient network error`() = runTest {
        // Not only a 404: a timeout while looking at the permissions must not publish the folder either.
        repository.getFolderPublicTokenResult = Result.failure(RuntimeException("timeout"))

        useCase.getPublicLink(account, folderId = 1)

        assertTrue(repository.createFolderPublicTokenCalls.isEmpty())
    }

    // MARK: - createPublicLink

    @Test
    fun `createPublicLink returns url with token`() = runTest {
        repository.createFolderPublicTokenResult = Result.success("created-token")

        val result = useCase.createPublicLink(account, folderId = 1)

        assertTrue(result.isSuccess)
        val url = result.getOrNull()!!
        assertTrue(url.contains("created-token"))
        assertTrue(url.startsWith("https://cloud.example.com"))
    }

    // MARK: - deletePublicLink

    @Test
    fun `deletePublicLink delegates to repository`() = runTest {
        val result = useCase.deletePublicLink(account, folderId = 1)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.deleteFolderPublicTokenCalls.size)
    }

    // MARK: - isPubliclyShared
}
