package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SyncBookmarksUseCaseTest {

    private lateinit var repository: FakeBookmarksRepository
    private lateinit var useCase: SyncBookmarksUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeBookmarksRepository()
        useCase = SyncBookmarksUseCase(repository)
    }

    // MARK: - getFolderHash

    @Test
    fun `getFolderHash delegates to repository`() = runTest {
        repository.getFolderHashResult = Result.success("hash-abc")

        val result = useCase.getFolderHash(account)

        assertTrue(result.isSuccess)
        assertEquals("hash-abc", result.getOrNull())
    }

    // MARK: - needsSync

    @Test
    fun `needsSync returns true when hashes differ`() = runTest {
        repository.getFolderHashResult = Result.success("remote-hash")

        val result = useCase.needsSync(account, localHash = "local-hash")

        assertTrue(result)
    }

    @Test
    fun `needsSync returns false when hashes match`() = runTest {
        repository.getFolderHashResult = Result.success("same-hash")

        val result = useCase.needsSync(account, localHash = "same-hash")

        assertFalse(result)
    }

    @Test
    fun `needsSync returns false when remote fails`() = runTest {
        repository.getFolderHashResult = Result.failure(RuntimeException("Error"))

        val result = useCase.needsSync(account, localHash = "any")

        assertFalse(result)
    }

    // MARK: - syncAllBookmarks

    @Test
    fun `syncAllBookmarks returns all bookmarks and folders`() = runTest {
        val folders = listOf(testFolder(id = 1), testFolder(id = 2))
        val bookmarks = listOf(testBookmark(id = 1), testBookmark(id = 2))
        repository.getFolderHierarchyResult = Result.success(folders)
        repository.getBookmarksResult = Result.success(bookmarks)

        val result = useCase.syncAllBookmarks(account)

        assertTrue(result.isSuccess)
        val syncResult = result.getOrNull()!!
        assertEquals(2, syncResult.totalFolders)
    }

    @Test
    fun `syncAllBookmarks reports progress`() = runTest {
        val folders = listOf(testFolder(id = 1))
        repository.getFolderHierarchyResult = Result.success(folders)
        repository.getBookmarksResult = Result.success(emptyList())

        val progressReports = mutableListOf<Pair<Int, Int>>()
        useCase.syncAllBookmarks(account) { current, total ->
            progressReports.add(current to total)
        }

        // Should have: root folder progress + 1 subfolder progress = 2 reports
        assertEquals(2, progressReports.size)
    }

    @Test
    fun `syncAllBookmarks propagates folder hierarchy failure`() = runTest {
        repository.getFolderHierarchyResult = Result.failure(RuntimeException("Network error"))

        val result = useCase.syncAllBookmarks(account)

        assertTrue(result.isFailure)
    }

    // MARK: - exportToHtml

    @Test
    fun `exportToHtml delegates to repository`() = runTest {
        repository.exportBookmarksResult = Result.success("<html>export</html>")

        val result = useCase.exportToHtml(account)

        assertTrue(result.isSuccess)
    }

    // MARK: - getModifiedBookmarks

    @Test
    fun `getModifiedBookmarks filters by timestamp`() = runTest {
        val bookmarks = listOf(
            testBookmark(id = 1, lastmodified = 2000L),
            testBookmark(id = 2, lastmodified = 500L),
            testBookmark(id = 3, lastmodified = 1500L)
        )
        repository.getBookmarksResult = Result.success(bookmarks)

        val result = useCase.getModifiedBookmarks(account, sinceTimestamp = 1000L)

        assertTrue(result.isSuccess)
        val modified = result.getOrNull()!!
        assertEquals(2, modified.size)
        assertTrue(modified.any { it.id == 1 })
        assertTrue(modified.any { it.id == 3 })
    }

    @Test
    fun `getModifiedBookmarks uses added when lastmodified is null`() = runTest {
        val bookmarks = listOf(
            testBookmark(id = 1, lastmodified = null, added = 2000L),
            testBookmark(id = 2, lastmodified = null, added = 500L)
        )
        repository.getBookmarksResult = Result.success(bookmarks)

        val result = useCase.getModifiedBookmarks(account, sinceTimestamp = 1000L)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull()?.size)
        assertEquals(1, result.getOrNull()?.first()?.id)
    }

    // MARK: - getBookmarksStatistics

    @Test
    fun `getBookmarksStatistics returns correct counts`() = runTest {
        val bookmarks = listOf(
            testBookmark(id = 1, available = true, tags = listOf("kotlin")),
            testBookmark(id = 2, available = false, tags = emptyList()),
            testBookmark(id = 3, available = true, archivedFile = 1, tags = listOf("kotlin", "android"))
        )
        repository.getBookmarksResult = Result.success(bookmarks)
        repository.getTagsResult = Result.success(listOf("kotlin", "android"))
        repository.getFolderHierarchyResult = Result.success(listOf(testFolder()))

        val result = useCase.getBookmarksStatistics(account)

        assertTrue(result.isSuccess)
        val stats = result.getOrNull()!!
        assertEquals(3, stats.totalBookmarks)
        assertEquals(1, stats.totalFolders)
        assertEquals(2, stats.totalTags)
        assertEquals(1, stats.unavailableBookmarks)
        assertEquals(1, stats.archivedBookmarks)
        assertEquals(1, stats.bookmarksWithoutTags)
    }

    @Test
    fun `getBookmarksStatistics propagates failure`() = runTest {
        repository.getBookmarksResult = Result.failure(RuntimeException("Error"))

        val result = useCase.getBookmarksStatistics(account)

        assertTrue(result.isFailure)
    }
}
