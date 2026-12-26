package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.RefusedNoteChange
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Each test leaves pending items in ONE module only: if a module is missing from the sum, the test that
 * fails says which one.
 */
class ObservePendingOfflineChangesUseCaseTest {

    private val account = testAccount()

    private fun useCase(deck: Int = 0, notes: Int = 0, bookmarks: Int = 0, news: Int = 0, conflicts: Int = 0) =
        ObservePendingOfflineChangesUseCase(
            deckSyncManager = FakeDeckSync(deck),
            notesSyncManager = FakeNotesSync(notes, conflicts),
            bookmarksSyncManager = FakeBookmarksSync(bookmarks),
            newsSyncManager = FakeNewsSync(news)
        )

    @Test
    fun `a News change pending sync is counted`() = runTest {
        assertEquals(1, useCase(news = 1)(account).first())
    }

    @Test
    fun `News is left out when asked - the other three still count`() = runTest {
        assertEquals(0, useCase(news = 5)(account, includeNews = false).first())
        assertEquals(6, useCase(deck = 1, notes = 2, bookmarks = 3, news = 5)(account, includeNews = false).first())
    }

    @Test
    fun `a Deck change pending sync is counted`() = runTest {
        assertEquals(1, useCase(deck = 1)(account).first())
    }

    @Test
    fun `a Notes change pending sync is counted`() = runTest {
        assertEquals(1, useCase(notes = 1)(account).first())
    }

    @Test
    fun `a Bookmarks change pending sync is counted`() = runTest {
        assertEquals(1, useCase(bookmarks = 1)(account).first())
    }

    @Test
    fun `the four modules add up`() = runTest {
        assertEquals(10, useCase(deck = 1, notes = 2, bookmarks = 3, news = 4)(account).first())
    }

    @Test
    fun `a note in conflict does not go up by itself but would be lost`() = runTest {
        assertEquals(1, useCase(deck = 1, conflicts = 2)(account).first())
        assertEquals(3, useCase(deck = 1, conflicts = 2).onlyHere(account).first())
    }

    @Test
    fun `nothing pending is zero`() = runTest {
        assertEquals(0, useCase()(account).first())
    }
}

private class FakeDeckSync(private val pending: Int) : SyncManager {
    override suspend fun syncPendingOperations(account: NextcloudAccount, serverBoards: MutableList<Board>?) =
        Result.success(0)
    override suspend fun getPendingSyncCount() = pending
    override fun observePendingSyncCount(): Flow<Int> = flowOf(pending)
    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> = flowOf(emptyList())
}

private class FakeNotesSync(private val pending: Int, private val conflicts: Int) : NotesSyncManagerContract {
    override suspend fun pushPending(account: NextcloudAccount) = Result.success(0)

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> = flowOf(pending)
    override fun observeConflictCount(account: NextcloudAccount): Flow<Int> = flowOf(conflicts)
    override fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>> = flowOf(emptySet())
    override val refusedChanges = MutableStateFlow<List<RefusedNoteChange>>(emptyList())
    override fun refusedChangesShown(shown: List<RefusedNoteChange>) { refusedChanges.value -= shown }
}

private class FakeBookmarksSync(private val pending: Int) : BookmarksSyncManagerContract {
    override fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>> = flowOf(emptySet())
    override suspend fun pushPending(account: NextcloudAccount) = Result.success(0)
    override val notices = MutableStateFlow<List<UiText>>(emptyList())
    override fun noticesShown(shown: List<UiText>) { notices.value -= shown }

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> = flowOf(pending)
}

private class FakeNewsSync(private val pending: Int) : NewsSyncManagerContract {
    override suspend fun pushPendingChanges(accountId: String, waitForInFlight: Boolean) = Result.success(0)

    override suspend fun performFullSync(accountId: String, waitForInFlight: Boolean) = Result.success(Unit)
    override fun observePendingSyncCount(accountId: String): Flow<Int> = flowOf(pending)
}
