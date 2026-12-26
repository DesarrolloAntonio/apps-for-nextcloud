package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarksServer
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.data.repository.deck.StubActivityApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.comment.CommentRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.news.FakeNewsRoom
import com.desarrollodroide.nextcloudapps.data.repository.news.FakeNewsServer
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNoteDao
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.ObservePendingOfflineChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.PendingSyncOutcome
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SyncAllPendingChangesUseCase
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.AppPasswordResult
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.UserInfo
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What the background upload says when it ends. Android decides with [PendingSyncOutcome.allSucceeded] whether to try
 * again, so saying that all went well with something still waiting leaves it there until the app is opened.
 *
 * The four modules are the real ones, each one with its server.
 */
class QueueLeftBehindTest {

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")

    private val notesServer = FakeNotesServer(lastId = 50_000)
    private val noteDao = FakeNoteDao()
    private val notes = NotesRepositoryImpl(notesServer, noteDao)

    private val bookmarksServer = FakeBookmarksServer()
    private val bookmarkDao = FakeBookmarkDao()
    private val bookmarkFolderDao = FakeBookmarkFolderDao()
    private val bookmarkTagDao = FakeBookmarkTagDao()
    private val bookmarks =
        BookmarksRepositoryImpl(bookmarksServer, bookmarkDao, bookmarkFolderDao, bookmarkTagDao, MapSettings())

    private val deckServer = FakeDeckServer()
    private var askedToDeck = 0

    private class Ending(val outcome: PendingSyncOutcome, val stillWaiting: Int)

    private suspend fun TestScope.upload(): Ending {
        val auth = AuthRepositoryImpl(
            NobodyAsks, SettingsInMemory(), NextcloudNetworkSession(), StandardTestDispatcher(testScheduler)
        )
        auth.saveSession(account).getOrThrow()

        val db = FakeDeckDatabase()
        val settings = MapSettings()
        val deckSync = DeckSyncManager(
            deckServer, deckServer,
            BoardRepositoryImpl(deckServer, StubActivityApi(), db, settings, { it() }) { 0 },
            StackRepositoryImpl(deckServer, db, settings, inTransaction = { it() }),
            CardRepositoryImpl(deckServer, db, { it() }) { 0 },
            CommentRepositoryImpl(deckServer, db.commentDao())
        )
        val room = FakeNewsRoom()
        val newsSync =
            NewsSyncManager(FakeNewsServer(), room.itemDao, room.feedDao, room.folderDao, NewsSyncMemory(MapSettings()))
        val notesSync = NotesSyncManager(notesServer, noteDao)
        val bookmarksSync = BookmarksSyncManager(bookmarksServer, bookmarkDao, bookmarkFolderDao, bookmarkTagDao)

        val upload = SyncAllPendingChangesUseCase(
            auth, ObservePendingOfflineChangesUseCase(deckSync, notesSync, bookmarksSync, newsSync),
            deckSync, notesSync, bookmarksSync, newsSync
        )
        return Ending(upload(), upload.pendingCount())
    }

    private suspend fun writeANote() {
        notes.saveDraft(account, noteId = null, NoteDraft("Shopping", "Milk", ""), opened = null).getOrThrow()
    }

    private suspend fun saveABookmarkOffline() {
        bookmarksServer.isOffline = true
        bookmarks.createBookmark(account, "https://example.org", "Example", "", folders = listOf(-1)).getOrThrow()
        bookmarksServer.isOffline = false
    }

    // ── What works ──

    @Test
    fun `when everything goes up it says so`() = runTest {
        writeANote()
        saveABookmarkOffline()

        val ending = upload()

        assertEquals(0, ending.stillWaiting)
        assertTrue(ending.outcome.allSucceeded)
    }

    @Test
    fun `with the whole server down it says that something failed`() = runTest {
        writeANote()
        notesServer.before = { throw HttpException(503, "Service Unavailable") }
        deckServer.before = { throw HttpException(503, "Service Unavailable") }

        val ending = upload()

        assertEquals(1, ending.stillWaiting)
        assertFalse(ending.outcome.allSucceeded)
    }

    // ── What does not ──

    @Test
    fun `if only Notes fails it says that something failed`() = runTest {
        writeANote()
        notesServer.before = { throw HttpException(503, "Service Unavailable") }

        val ending = upload()

        assertEquals(1, ending.stillWaiting)
        assertFalse(ending.outcome.allSucceeded, "it says that all went well with ${ending.stillWaiting} change waiting")
    }

    @Test
    fun `if only Bookmarks fails it says that something failed`() = runTest {
        saveABookmarkOffline()
        bookmarksServer.isOffline = true

        val ending = upload()

        assertEquals(1, ending.stillWaiting)
        assertFalse(ending.outcome.allSucceeded, "it says that all went well with ${ending.stillWaiting} change waiting")
    }

    @Test
    fun `with nothing of Deck waiting its boards are not downloaded`() = runTest {
        deckServer.before = { askedToDeck++ }

        upload()

        assertEquals(0, askedToDeck, "requests to Deck")
    }

    @Test
    fun `on a server without Deck everything can go well`() = runTest {
        writeANote()
        deckServer.before = { throw HttpException(404, "Not Found") }

        val ending = upload()

        assertEquals(0, ending.stillWaiting)
        assertTrue(ending.outcome.allSucceeded, "nothing is waiting, and it says that ${ending.outcome.failedModules} failed")
    }
}

private object NobodyAsks : NextcloudAuthApi {
    override suspend fun getUserInfo(serverUrl: String, username: String, appPassword: String) = UserInfo(id = username)
    override suspend fun startLoginFlow(serverUrl: String): LoginFlowResponse = notUsed()
    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? = notUsed()
    override suspend fun getAppPassword(serverUrl: String, username: String, password: String): AppPasswordResult =
        notUsed()
    override suspend fun getAppPasswordFromOneTime(
        serverUrl: String, username: String, oneTimePassword: String
    ): AppPasswordResult = notUsed()
    override suspend fun verifyServer(serverUrl: String): Boolean = notUsed()
    override suspend fun validateServer(serverUrl: String): ServerValidationResult = notUsed()
    override suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult = notUsed()
    override suspend fun deleteAppPassword(serverUrl: String, username: String, appPassword: String) = true
    private fun notUsed(): Nothing = throw AssertionError("should not be called in this test")
}
