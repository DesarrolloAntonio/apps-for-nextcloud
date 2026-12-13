package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * QA-A1-01 (2026-09-11): el aviso del logout se había quedado sin los pendientes de **News**. Cada
 * test deja pendientes en UN solo módulo, así que si alguien quita un módulo de la suma, falla el
 * suyo — y no los demás, que es lo que dice cuál se ha perdido.
 */
class ObservePendingOfflineChangesUseCaseTest {

    private val account = testAccount()

    private fun useCase(deck: Int = 0, notes: Int = 0, bookmarks: Int = 0, news: Int = 0) =
        ObservePendingOfflineChangesUseCase(
            deckSyncManager = FakeDeckSync(deck),
            notesSyncManager = FakeNotesSync(notes),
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

private class FakeNotesSync(private val pending: Int) : NotesSyncManagerContract {
    override suspend fun pushPending(account: NextcloudAccount) = Result.success(0)
    override suspend fun pullUpdates(account: NextcloudAccount) = Result.success(Unit)
    override suspend fun performFullSync(account: NextcloudAccount) = Result.success(Unit)
    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> = flowOf(pending)
    override fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>> = flowOf(emptySet())
    override fun observeConflictCount(account: NextcloudAccount): Flow<Int> = flowOf(0)
}

private class FakeBookmarksSync(private val pending: Int) : BookmarksSyncManagerContract {
    override suspend fun pushPending(account: NextcloudAccount) = Result.success(0)
    override val lastPushErrors: List<String> = emptyList()
    override suspend fun pullUpdates(account: NextcloudAccount) = Result.success(Unit)
    override suspend fun performFullSync(account: NextcloudAccount) = Result.success(Unit)
    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> = flowOf(pending)
}

private class FakeNewsSync(private val pending: Int) : NewsSyncManagerContract {
    override suspend fun pushPendingChanges(accountId: String, waitForInFlight: Boolean) = Result.success(0)
    override suspend fun pullUpdates(accountId: String) = Result.success(Unit)
    override suspend fun performFullSync(accountId: String) = Result.success(Unit)
    override fun observePendingSyncCount(accountId: String): Flow<Int> = flowOf(pending)
}
