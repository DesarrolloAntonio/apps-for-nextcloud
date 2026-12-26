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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [SyncAllPendingChangesUseCase]: what WorkManager (Android) and the move to the foreground
 * (iOS) trigger. It has to upload all four modules, and one failing must not stop the others.
 */
class SyncAllPendingChangesUseCaseTest {

    private val deck = PushRecorder()
    private val notes = PushRecorder()
    private val bookmarks = PushRecorder()
    private val news = PushRecorder()

    private fun useCase(session: NextcloudAccount? = testAccount()): SyncAllPendingChangesUseCase {
        val auth = FakeAuthRepository().apply { currentSession = session }
        val deckSync = RecordingDeckSync(deck)
        val notesSync = RecordingNotesSync(notes)
        val bookmarksSync = RecordingBookmarksSync(bookmarks)
        val newsSync = RecordingNewsSync(news)
        return SyncAllPendingChangesUseCase(
            authRepository = auth,
            observePendingChanges = ObservePendingOfflineChangesUseCase(deckSync, notesSync, bookmarksSync, newsSync),
            deckSyncManager = deckSync,
            notesSyncManager = notesSync,
            bookmarksSyncManager = bookmarksSync,
            newsSyncManager = newsSync
        )
    }

    @Test
    fun given_pendingInEveryModule_theFourArePushedAndAddedUp() = runTest {
        deck.synced = 1; notes.synced = 2; bookmarks.synced = 3; news.synced = 4

        val outcome = useCase()()

        assertEquals(10, outcome.synced)
        assertTrue(outcome.allSucceeded)
        assertEquals(listOf(1, 1, 1, 1), listOf(deck.calls, notes.calls, bookmarks.calls, news.calls))
    }

    @Test
    fun given_oneModuleFails_theOthersStillRun() = runTest {
        bookmarks.error = IllegalStateException("no network")
        deck.synced = 1

        val outcome = useCase()()

        assertEquals(listOf("bookmarks"), outcome.failedModules)
        assertEquals(1, outcome.synced)
        assertEquals(listOf(1, 1, 1), listOf(notes.calls, deck.calls, news.calls))
    }

    @Test
    fun given_aModuleThrows_itCountsAsFailedInsteadOfCrashing() = runTest {
        news.throws = RuntimeException("boom")

        val outcome = useCase()()

        assertEquals(listOf("news"), outcome.failedModules)
    }

    @Test
    fun given_aChangeIsLeftBehindWithoutAFailure_itIsNotAllDone() = runTest {
        notes.pending = 1

        val outcome = useCase()()

        assertEquals(emptyList(), outcome.failedModules)
        assertFalse(outcome.allSucceeded)
    }

    @Test
    fun given_noSession_nothingIsPushed() = runTest {
        val outcome = useCase(session = null)()

        assertTrue(outcome.allSucceeded)
        assertEquals(0, deck.calls + notes.calls + bookmarks.calls + news.calls)
    }

    @Test
    fun given_pendingChanges_pendingCountAddsTheFourModules() = runTest {
        deck.pending = 1; news.pending = 2

        assertEquals(3, useCase().pendingCount())
    }
}

private class PushRecorder {
    var synced = 0
    var pending = 0
    var error: Exception? = null
    var throws: Exception? = null
    var calls = 0

    fun push(): Result<Int> {
        calls++
        throws?.let { throw it }
        return error?.let { Result.failure(it) } ?: Result.success(synced)
    }
}

private class RecordingDeckSync(private val r: PushRecorder) : SyncManager {
    override suspend fun syncPendingOperations(account: NextcloudAccount, serverBoards: MutableList<Board>?) = r.push()
    override suspend fun getPendingSyncCount() = r.pending
    override fun observePendingSyncCount(): Flow<Int> = flowOf(r.pending)
    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> = flowOf(emptyList())
}

private class RecordingNotesSync(private val r: PushRecorder) : NotesSyncManagerContract {
    override suspend fun pushPending(account: NextcloudAccount) = r.push()

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> = flowOf(r.pending)
    override fun observeConflictCount(account: NextcloudAccount): Flow<Int> = flowOf(0)
    override fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>> = flowOf(emptySet())
    override val refusedChanges = MutableStateFlow<List<RefusedNoteChange>>(emptyList())
    override fun refusedChangesShown(shown: List<RefusedNoteChange>) { refusedChanges.value -= shown }
}

private class RecordingBookmarksSync(private val r: PushRecorder) : BookmarksSyncManagerContract {
    override fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>> = flowOf(emptySet())
    override suspend fun pushPending(account: NextcloudAccount) = r.push()
    override val notices = MutableStateFlow<List<UiText>>(emptyList())
    override fun noticesShown(shown: List<UiText>) { notices.value -= shown }

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> = flowOf(r.pending)
}

private class RecordingNewsSync(private val r: PushRecorder) : NewsSyncManagerContract {
    override suspend fun pushPendingChanges(accountId: String, waitForInFlight: Boolean) = r.push()

    override suspend fun performFullSync(accountId: String, waitForInFlight: Boolean) = Result.success(Unit)
    override fun observePendingSyncCount(accountId: String): Flow<Int> = flowOf(r.pending)
}
