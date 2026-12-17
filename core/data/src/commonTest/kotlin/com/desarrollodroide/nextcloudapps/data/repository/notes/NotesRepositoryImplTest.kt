package com.desarrollodroide.nextcloudapps.data.repository.notes

import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.data.database.dao.NoteDao
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.launch
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution

/** Notes ETag and conflict handling, plus the cache-clear coupling. */
class NotesRepositoryImplTest {

    private lateinit var fakeApi: FakeNotesApi
    private lateinit var fakeDao: FakeNoteDao
    private lateinit var repository: NotesRepositoryImpl

    private val accountA = NextcloudAccount(
        id = "account-a",
        serverUrl = "https://cloud.test.com",
        username = "alice",
        appPassword = "pass-a",
        displayName = "Alice"
    )
    private val accountAId = "alice@https://cloud.test.com"

    private val accountB = NextcloudAccount(
        id = "account-b",
        serverUrl = "https://other.test.com",
        username = "bob",
        appPassword = "pass-b",
        displayName = "Bob"
    )

    @BeforeTest
    fun setup() {
        fakeApi = FakeNotesApi()
        fakeDao = FakeNoteDao()
        repository = NotesRepositoryImpl(
            notesApi = fakeApi,
            noteDao = fakeDao
        )
    }

    // ==================== getNotes — ETag handling ====================

    @Test
    fun getNotes_fullQuery_capturesAndReusesPerAccountEtag() = runTest {
        fakeApi.etagToReturn = "etag-1"
        fakeApi.notesToReturn = listOf(dto(id = 1))

        repository.getNotes(accountA)
        repository.getNotes(accountA)

        assertEquals(2, fakeApi.getNotesCalls.size)
        // First call has nothing cached yet
        assertNull(fakeApi.getNotesCalls[0].ifNoneMatch)
        // Second call must send the ETag captured from the first response
        assertEquals("etag-1", fakeApi.getNotesCalls[1].ifNoneMatch)
    }

    @Test
    fun getNotes_categoryQuery_neverSendsConditionalEtag() = runTest {
        // The cached ETag belongs to the FULL query; sent on a category request it would produce a spurious 304
        // that returns ALL notes.
        fakeApi.etagToReturn = "etag-1"
        fakeApi.notesToReturn = listOf(dto(id = 1, category = "work"))

        repository.getNotes(accountA) // caches etag-1
        repository.getNotes(accountA, category = "work")

        val categoryCall = fakeApi.getNotesCalls[1]
        assertEquals("work", categoryCall.category)
        assertNull(categoryCall.ifNoneMatch)
    }

    @Test
    fun getNotes_categoryQuery_doesNotOverwriteFullQueryEtag() = runTest {
        fakeApi.etagToReturn = "etag-full"
        fakeApi.notesToReturn = listOf(dto(id = 1, category = "work"))
        repository.getNotes(accountA) // caches etag-full

        fakeApi.etagToReturn = "etag-category" // server returns a different etag now
        repository.getNotes(accountA, category = "work")

        repository.getNotes(accountA)
        // The full query must still use the FULL-query etag, not the category one
        assertEquals("etag-full", fakeApi.getNotesCalls[2].ifNoneMatch)
    }

    @Test
    fun getNotes_etagIsIsolatedPerAccount() = runTest {
        // Account A's ETag must never be sent as account B's If-None-Match.
        fakeApi.etagToReturn = "etag-alice"
        fakeApi.notesToReturn = listOf(dto(id = 1))

        repository.getNotes(accountA)
        repository.getNotes(accountB)

        assertNull(fakeApi.getNotesCalls[1].ifNoneMatch)

        // And each account keeps its own etag afterwards
        repository.getNotes(accountA)
        assertEquals("etag-alice", fakeApi.getNotesCalls[2].ifNoneMatch)
    }

    @Test
    fun getNotes_304_returnsCachedNotes() = runTest {
        fakeDao.stored.add(entity(id = 1, accountId = accountAId, title = "Cached"))
        fakeApi.throwOnGetNotes = NotModifiedException()

        val result = repository.getNotes(accountA)

        assertTrue(result.isSuccess)
        val notes = result.getOrThrow()
        assertEquals(1, notes.size)
        assertEquals("Cached", notes[0].title)
    }

    @Test
    fun getNotes_304_withCategory_filtersCacheDefensively() = runTest {
        fakeDao.stored.add(entity(id = 1, accountId = accountAId, category = "work"))
        fakeDao.stored.add(entity(id = 2, accountId = accountAId, category = "home"))
        fakeApi.throwOnGetNotes = NotModifiedException()

        val result = repository.getNotes(accountA, category = "work")

        assertTrue(result.isSuccess)
        val notes = result.getOrThrow()
        assertEquals(1, notes.size)
        assertEquals("work", notes[0].category)
    }

    @Test
    fun getNotes_success_cachesNotesForAccount() = runTest {
        fakeApi.notesToReturn = listOf(dto(id = 1), dto(id = 2))

        repository.getNotes(accountA)

        assertEquals(2, fakeDao.stored.size)
        assertTrue(fakeDao.stored.all { it.accountId == accountAId })
    }

    @Test
    fun getNotes_networkError_returnsFailure() = runTest {
        fakeApi.throwOnGetNotes = HttpException(500, "boom")

        val result = repository.getNotes(accountA)

        assertTrue(result.isFailure)
    }

    // ==================== updateNote — If-Match / conflicts ====================

    @Test
    fun updateNote_sendsIfMatchFromCachedEtag() = runTest {
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "abc123"))

        repository.updateNote(accountA, noteId = 5, title = "New title")

        assertEquals(1, fakeApi.updateCalls.size)
        assertEquals("abc123", fakeApi.updateCalls[0].ifMatch)
    }

    @Test
    fun updateNote_withoutCachedNote_returnsFailure() = runTest {
        // Offline-first: editing a note that isn't in the local SoT can't build an optimistic
        // update, so it fails and never reaches the API.
        val result = repository.updateNote(accountA, noteId = 5, title = "New title")

        assertTrue(result.isFailure)
        assertTrue(fakeApi.updateCalls.isEmpty())
    }

    @Test
    fun updateNote_withBlankCachedEtag_sendsNoIfMatch() = runTest {
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = ""))

        repository.updateNote(accountA, noteId = 5, title = "New title")

        assertNull(fakeApi.updateCalls[0].ifMatch)
    }

    @Test
    fun updateNote_412_marksConflictAndKeepsLocalEdit() = runTest {
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "stale"))
        fakeApi.throwOnUpdate = HttpException(412, "Precondition Failed")
        // stashConflict fetches the server's current version via getNote.
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "remote-etag"))

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        // Offline-first: the 412 does not surface — the local edit is kept and parked CONFLICT.
        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.CONFLICT, stored.syncStatus)
        assertEquals("edited", stored.content)                  // local edit preserved
        assertEquals("content 5", stored.conflictRemoteContent) // server version stashed
    }

    @Test
    fun updateNote_otherHttpError_keepsPendingUpdate() = runTest {
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.throwOnUpdate = HttpException(500, "Server error")

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        // Offline-first: keep the local edit, queue it as PENDING_UPDATE for the next sync.
        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.PENDING_UPDATE, stored.syncStatus)
        assertEquals("edited", stored.content)
    }

    @Test
    fun `a 412 on a read-only note is NOT counted as saved`() = runTest {
        // The Notes server answers **412** —not 403— to a PUT on a note shared read-only. `stashConflict`
        // reverts the row, so with a success the user would read "Note updated" over a text that no longer
        // exists anywhere.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.throwOnUpdate = HttpException(412, "Precondition Failed")
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "remote-etag", readonly = true))

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        assertTrue(result.isFailure, "it cannot be said \"saved\" about something the server rejected")
        val stored = fakeDao.stored.single { it.id == 5 }
        assertTrue(stored.readonly)
        assertEquals(NotesSyncStatus.SYNCED, stored.syncStatus, "nothing is left in the queue")
        assertEquals("content 5", stored.content, "the server wins")
    }

    @Test
    fun `a 412 from a REAL conflict is still a successful save`() = runTest {
        // The negative pair: the normal 412 —the note changed elsewhere— cannot start failing, because
        // the local edit is kept and resolved from the conflict tray.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "stale"))
        fakeApi.throwOnUpdate = HttpException(412, "Precondition Failed")
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "remote-etag", readonly = false))

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        assertTrue(result.isSuccess)
        assertEquals(NotesSyncStatus.CONFLICT, fakeDao.stored.single { it.id == 5 }.syncStatus)
    }

    @Test
    fun `a 412 because someone else marked it favorite does not swallow the category change`() = runTest {
        // Online path. The row's etag is stale because someone marked the note favorite from the web, so the
        // category PUT gets a 412. That the server content equals ours does not mean the row is uploaded: the
        // category would never arrive and the next refresh would bring back the old one.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "fresh").copy(favorite = true))
        fakeApi.currentEtagOnServer = "fresh"

        val result = repository.updateNote(accountA, noteId = 5, category = "QA_New")

        assertTrue(result.isSuccess)
        val server = fakeApi.notesToReturn.single()
        assertEquals("QA_New", server.category, "the category has to reach the server")
        assertEquals(true, server.favorite, "and what the other person marked stays")
        val row = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.SYNCED, row.syncStatus)
        assertEquals("QA_New", row.category)
        assertEquals(true, row.favorite, "the row adopts what the server returned")
    }

    @Test
    fun `a 412 from our own write resends nothing`() = runTest {
        // The pair of the previous one: if the server ALREADY has what we sent (two overlapping saves of
        // the same note), there is nothing to resend. Without this, "resend" would pass just the same
        // with code that repeated the PUT after any 412.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.notesToReturn = listOf(dto(id = 5, category = "QA_New", etag = "fresh"))
        fakeApi.currentEtagOnServer = "fresh"

        repository.updateNote(accountA, noteId = 5, category = "QA_New")

        assertEquals(1, fakeApi.updateCalls.size, "only the PUT that got the 412")
        assertEquals(NotesSyncStatus.SYNCED, fakeDao.stored.single { it.id == 5 }.syncStatus)
    }

    @Test
    fun `an edit queued offline uploads with the next one even if it is another field`() = runTest {
        // There is text written offline that the queue has not uploaded yet and the user marks the note
        // favorite. If the PUT carried only `favorite` and the row were counted as uploaded, the next refresh
        // would overwrite the text with the server's.
        fakeDao.stored.add(
            entity(id = 5, accountId = accountAId, etag = "e5", syncStatus = NotesSyncStatus.PENDING_UPDATE)
                .copy(content = "text written offline", pendingFields = "content")
        )
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "e5"))
        fakeApi.currentEtagOnServer = "e5"

        repository.updateNote(accountA, noteId = 5, favorite = true)

        val server = fakeApi.notesToReturn.single()
        assertEquals("text written offline", server.content, "the earlier text has to upload")
        assertEquals(true, server.favorite)
        assertEquals(NotesSyncStatus.SYNCED, fakeDao.stored.single { it.id == 5 }.syncStatus)
    }

    @Test
    fun `with nothing pending - marking favorite sends only the favorite`() = runTest {
        // The pair: the PUT cannot carry the whole row either, or it would overwrite what someone else has
        // changed on the web.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "e5"))
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "e5"))
        fakeApi.currentEtagOnServer = "e5"

        repository.updateNote(accountA, noteId = 5, favorite = true)

        val put = fakeApi.updateCalls.single()
        assertEquals(true, put.favorite)
        assertNull(put.content, "the text was not touched: it is not sent")
        assertNull(put.category)
        assertNull(put.title)
    }

    @Test
    fun `a 401 on save does NOT mark the note read-only - it leaves it queued`() = runTest {
        // A 401 is the session, not the note. Taken for a rejection, it would mark the user's own note
        // READ-ONLY —forever: the list cannot unmark it— and throw away what was written. The pair is the 403
        // test below.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.throwOnUpdate = HttpException(401, "Unauthorized")

        val result = repository.updateNote(accountA, noteId = 5, content = "what I write")

        assertTrue(result.isSuccess)
        val row = fakeDao.stored.single { it.id == 5 }
        assertTrue(!row.readonly, "the note is the user's: it cannot end up read-only")
        assertEquals("what I write", row.content, "what was written stays")
        assertEquals(NotesSyncStatus.PENDING_UPDATE, row.syncStatus, "and it uploads on the next entry")
    }

    @Test
    fun `a 403 on save is NOT queued - it marks the note read-only`() = runTest {
        // Treated as "we could not reach the server", the user would read "Note updated" and the row would
        // be retried forever against a server that always says no.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.throwOnUpdate = HttpException(403, "Forbidden")

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        assertTrue(result.isFailure)
        val stored = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.SYNCED, stored.syncStatus, "nothing is left in the queue")
        assertEquals("content 5", stored.content, "the rejected edit does not stay locally")
        assertTrue(stored.readonly, "and the screen can stop offering Edit")
    }

    @Test
    fun `but a network failure STILL queues the edit`() = runTest {
        // The negative pair: if any failure undid the edit, it would take the offline queue with it. Only a 403
        // from the server does.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.throwOnUpdate = RuntimeException("Unable to resolve host")

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.PENDING_UPDATE, stored.syncStatus)
        assertEquals("edited", stored.content)
        assertTrue(!stored.readonly, "a network failure says nothing about permissions")
    }

    @Test
    fun updateNote_success_cachesUpdatedNote() = runTest {
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))

        val result = repository.updateNote(accountA, noteId = 5, title = "Edited")

        assertTrue(result.isSuccess)
        val cached = fakeDao.stored.single { it.id == 5 }
        assertEquals("updated-etag", cached.etag)
    }

    // ==================== clearLocalCache ====================

    @Test
    fun clearLocalCache_clearsDbAndConditionalEtags() = runTest {
        fakeApi.etagToReturn = "etag-1"
        fakeApi.notesToReturn = listOf(dto(id = 1))
        repository.getNotes(accountA) // caches notes + etag

        repository.clearLocalCache()

        assertTrue(fakeDao.stored.isEmpty())
        // The next full fetch must NOT be conditional: a surviving ETag would
        // 304 against an empty cache and show an empty list.
        repository.getNotes(accountA)
        assertNull(fakeApi.getNotesCalls[1].ifNoneMatch)
    }

    // ==================== create / delete / cached reads ====================

    @Test
    fun createNote_cachesCreatedNote() = runTest {
        val result = repository.createNote(
            account = accountA,
            title = "New",
            content = "body",
            category = "work",
            favorite = false
        )

        assertTrue(result.isSuccess)
        val cached = fakeDao.stored.single()
        assertEquals(100, cached.id)
        assertEquals(accountAId, cached.accountId)
    }

    @Test
    fun deleteNote_removesFromServerAndCache() = runTest {
        fakeDao.stored.add(entity(id = 7, accountId = accountAId))

        val result = repository.deleteNote(accountA, noteId = 7)

        assertTrue(result.isSuccess)
        assertTrue(fakeApi.deletedIds.contains(7))
        assertTrue(fakeDao.stored.none { it.id == 7 })
    }

    // ==================== Offline-first writes ====================

    @Test
    fun createNote_offline_keepsOptimisticPendingCreate() = runTest {
        fakeApi.throwOnCreate = HttpException(503, "offline")

        val result = repository.createNote(accountA, "Draft", "body", "work", false)

        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single()
        assertTrue(stored.id < 0)                                       // temporary negative id
        assertEquals(NotesSyncStatus.PENDING_CREATE, stored.syncStatus)
        assertEquals("Draft", stored.title)
    }

    @Test
    fun deleteNote_offline_softDeletesKeepingTheRow() = runTest {
        fakeDao.stored.add(entity(id = 7, accountId = accountAId, etag = "e7"))
        fakeApi.throwOnDelete = HttpException(503, "offline")

        val result = repository.deleteNote(accountA, noteId = 7)

        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.PENDING_DELETE, stored.syncStatus) // soft-delete, row survives
    }

    @Test
    fun `a 401 when deleting the note leaves the delete queued`() = runTest {
        // With the session revoked, the delete waits; it is not undone like a rejection.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "e"))
        fakeApi.throwOnDelete = HttpException(401, "Unauthorized")

        val result = repository.deleteNote(accountA, noteId = 5)

        assertTrue(result.isSuccess)
        assertEquals(NotesSyncStatus.PENDING_DELETE, fakeDao.stored.single { it.id == 5 }.syncStatus)
    }

    @Test
    fun `a 403 when deleting the note returns it to the list and reports it`() = runTest {
        // The guard for read-only notes does not fire because the API LIST says `readonly=false` (a server
        // quirk), so the 403 is the only notice. Without handling it, the note would disappear from the list
        // and stay PENDING_DELETE forever while still on the server.
        fakeDao.stored.add(entity(id = 7, accountId = accountAId, etag = "e7"))
        fakeApi.throwOnDelete = HttpException(403, "Forbidden")

        val result = repository.deleteNote(accountA, noteId = 7)

        assertTrue(result.isFailure, "the user has to be told it was not deleted")
        val stored = fakeDao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.SYNCED, stored.syncStatus, "and the note is visible again: it still exists")
    }

    @Test
    fun deleteNote_offlineCreatedNote_hardDeletesLocally() = runTest {
        // A note created offline (negative id) never reached the server → just drop it.
        fakeDao.stored.add(
            entity(id = -123, accountId = accountAId, syncStatus = NotesSyncStatus.PENDING_CREATE)
                .copy(postAttempted = false)
        )

        val result = repository.deleteNote(accountA, noteId = -123)

        assertTrue(result.isSuccess)
        assertTrue(fakeDao.stored.none { it.id == -123 })
        assertTrue(fakeApi.deletedIds.isEmpty())                        // nothing told to the server
    }

    @Test
    fun updateNote_onPendingCreate_staysPendingCreateAndSkipsApi() = runTest {
        fakeDao.stored.add(
            entity(id = -50, accountId = accountAId, syncStatus = NotesSyncStatus.PENDING_CREATE)
        )

        val result = repository.updateNote(accountA, noteId = -50, title = "Renamed")

        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single { it.id == -50 }
        assertEquals(NotesSyncStatus.PENDING_CREATE, stored.syncStatus) // still not on the server
        assertEquals("Renamed", stored.title)
        assertTrue(fakeApi.updateCalls.isEmpty())                       // no online update for a temp note
    }

    @Test
    fun updateNote_readonly_failsWithoutQueuing() = runTest {
        fakeDao.stored.add(entity(id = 9, accountId = accountAId).copy(readonly = true))

        val result = repository.updateNote(accountA, noteId = 9, title = "Nope")

        assertTrue(result.isFailure)
        assertTrue(fakeApi.updateCalls.isEmpty())
        assertEquals(NotesSyncStatus.SYNCED, fakeDao.stored.single { it.id == 9 }.syncStatus)
    }

    @Test
    fun `deleting a read-only note neither hides it nor leaves a zombie pending`() = runTest {
        // The delete is optimistic: the row goes to PENDING_DELETE and the list hides it at once. On a note
        // shared without write permission the server answers 403: the note has to come back, or it would be
        // hidden from the app and counted as pending forever while still alive on the server.
        fakeDao.stored.add(entity(id = 9, accountId = accountAId).copy(readonly = true))

        val result = repository.deleteNote(accountA, noteId = 9)

        assertTrue(result.isFailure, "it has to be reported, not queued")
        val row = fakeDao.stored.single { it.id == 9 }
        assertEquals(NotesSyncStatus.SYNCED, row.syncStatus, "the row cannot stay in PENDING_DELETE")
        assertTrue(fakeApi.deletedIds.isEmpty(), "it is not even tried against the server")
    }

    @Test
    fun `deleting a normal note still hides it and queues the delete`() = runTest {
        // The negative pair: without this, "it is not hidden" would pass just the same with code that
        // never deleted anything.
        fakeDao.stored.add(entity(id = 9, accountId = accountAId))

        val result = repository.deleteNote(accountA, noteId = 9)

        assertTrue(result.isSuccess)
        assertTrue(fakeDao.stored.none { it.id == 9 }, "the server confirmed: the row goes away")
        assertEquals(listOf(9), fakeApi.deletedIds)
    }

    @Test
    fun `after creating a note - the next pull is NOT conditional`() = runTest {
        // The list ETag is a hash of the content, so it goes back to an earlier value when the server
        // goes back to an earlier state: creating a note changes it and deleting it brings it back. If the
        // app changes the list by itself and keeps sending the old ETag, the next load gets a 304 and
        // **does not prune**: a note deleted from another device would stay visible.
        fakeApi.etagToReturn = "etag-1"
        repository.getNotes(accountA)

        repository.createNote(accountA, title = "New", content = "x", category = "", favorite = false)
        repository.getNotes(accountA)

        assertNull(
            fakeApi.getNotesCalls.last().ifNoneMatch,
            "after creating, the list is requested in full"
        )
    }

    @Test
    fun `with nothing touched - the pull IS conditional`() = runTest {
        // The negative pair: the conditional request is what saves the whole download, and it cannot
        // be lost along the way.
        fakeApi.etagToReturn = "etag-1"
        repository.getNotes(accountA)

        repository.getNotes(accountA)

        assertEquals("etag-1", fakeApi.getNotesCalls.last().ifNoneMatch)
    }

    // ==================== Fixtures ====================

    // ==================== Pruning of notes deleted on the server ====================

    @Test
    fun getNotes_prunesSyncedNotesTheServerNoLongerReturns() = runTest {
        // Without pruning, a note deleted from the web or from another device would stay in the list, in search
        // and in the category counters until logout.
        fakeDao.stored += entity(id = 1, accountId = accountAId)
        fakeDao.stored += entity(id = 2, accountId = accountAId)
        fakeApi.notesToReturn = listOf(dto(id = 1))

        repository.getNotes(accountA)

        assertEquals(listOf(1), fakeDao.stored.filter { it.accountId == accountAId }.map { it.id })
    }

    @Test
    fun getNotes_neverPrunesNotesWithPendingLocalChanges() = runTest {
        fakeDao.stored += entity(id = 1, accountId = accountAId)
        fakeDao.stored += entity(id = 2, accountId = accountAId)
            .copy(syncStatus = NotesSyncStatus.PENDING_UPDATE)
        fakeApi.notesToReturn = emptyList()

        repository.getNotes(accountA)

        assertTrue(
            fakeDao.stored.any { it.id == 2 },
            "a note with unuploaded local changes was pruned"
        )
    }

    @Test
    fun getNotes_categoryQueryPrunesNothing() = runTest {
        // A response filtered by category says nothing about the other notes: using it to prune would
        // delete almost the whole cache.
        fakeDao.stored += entity(id = 1, accountId = accountAId)
        fakeDao.stored += entity(id = 2, accountId = accountAId)
        fakeApi.notesToReturn = listOf(dto(id = 1, category = "work"))

        repository.getNotes(accountA, category = "work")

        assertEquals(
            2, fakeDao.stored.count { it.accountId == accountAId },
            "a query by category pruned the whole cache"
        )
    }

    // ==================== Saving on the device ====================

    @Test
    fun `saving locally does not wait for the network`() = runTest {
        fakeDao.upsertNote(entity(id = 5, accountId = accountAId, content = "v1"))

        val saved = repository.saveDraft(accountA, 5, draft("v2"), draft("v1")).getOrThrow()

        assertEquals("v2", saved.content)
        assertEquals(NotesSyncStatus.PENDING_UPDATE, fakeDao.stored.single { it.id == 5 }.syncStatus)
        assertTrue(fakeApi.updateCalls.isEmpty())
    }

    @Test
    fun `saving on top of a text that changed meanwhile leaves both in conflict`() = runTest {
        // The editor was opened with v1; a sync brought v2 while something was being typed.
        fakeDao.upsertNote(entity(id = 5, accountId = accountAId, content = "v2 from the web", etag = "e2"))

        repository.saveDraft(accountA, 5, draft("v1 plus mine"), draft("v1")).getOrThrow()

        val row = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.CONFLICT, row.syncStatus)
        assertEquals("v1 plus mine", row.content)
        assertEquals("v2 from the web", row.conflictRemoteContent)
    }

    @Test
    fun `typing more in a note in conflict does not take it out of the conflict`() = runTest {
        fakeDao.upsertNote(
            entity(id = 5, accountId = accountAId, content = "mine", syncStatus = NotesSyncStatus.CONFLICT)
                .copy(conflictRemoteContent = "theirs")
        )

        repository.saveDraft(accountA, 5, draft("mine and more"), draft("mine")).getOrThrow()

        val row = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.CONFLICT, row.syncStatus)
        assertEquals("theirs", row.conflictRemoteContent)
    }

    @Test
    fun `deleting a note whose upload got no answer looks for it on the server`() = runTest {
        // The POST may have arrived. Deleted only here, the note would come back with the next list.
        fakeApi.throwOnCreate = RuntimeException("Socket timeout has expired")
        val created = repository.createNote(accountA, "Title", "text", "", false).getOrThrow()

        repository.deleteNote(accountA, created.id)

        val row = fakeDao.stored.single()
        assertEquals(NotesSyncStatus.PENDING_DELETE, row.syncStatus)
        assertEquals("text", row.sentContent)
    }

    @Test
    fun `an edit that was waiting is not lost when the note turns out to be read-only`() = runTest {
        // Something is added from the share sheet to a note that has an edit in the queue.
        fakeDao.upsertNote(
            entity(id = 7, accountId = accountAId).copy(
                content = "written offline", syncStatus = NotesSyncStatus.PENDING_UPDATE, pendingFields = "content"
            )
        )
        fakeApi.notesToReturn = listOf(NoteDTO(id = 7, title = "T", content = "theirs", readonly = true, etag = "x"))
        fakeApi.throwOnUpdate = HttpException(412, "Precondition Failed")

        val result = repository.updateNote(accountA, 7, content = "written offline and added")

        assertTrue(result.isFailure)
        val row = fakeDao.stored.single()
        assertEquals("written offline", row.content)
        assertEquals(NotesSyncStatus.PENDING_UPDATE, row.syncStatus)
    }

    @Test
    fun `saving a note that is gone creates it again`() = runTest {
        val saved = repository.saveDraft(accountA, 5, draft("my text"), draft("v1")).getOrThrow()

        assertTrue(saved.id < 0)
        val row = fakeDao.stored.single()
        assertEquals("my text", row.content)
        assertEquals(NotesSyncStatus.PENDING_CREATE, row.syncStatus)
    }

    @Test
    fun `two edits in the same second are told apart`() = runTest {
        // The upload of the first one must not count the second one as uploaded.
        fakeDao.upsertNote(entity(id = 5, accountId = accountAId, content = "v1"))

        repository.saveDraft(accountA, 5, draft("v2"), draft("v1"))
        val first = fakeDao.stored.single { it.id == 5 }.localModified
        repository.saveDraft(accountA, 5, draft("v3"), draft("v2"))

        assertTrue(fakeDao.stored.single { it.id == 5 }.localModified > first)
    }

    @Test
    fun `asking for a note with changes that are not uploaded gives the one on the device`() = runTest {
        // "Add to note" starts from here: with the server's text, the pending one would be lost.
        fakeDao.upsertNote(
            entity(id = 5, accountId = accountAId, content = "mine", syncStatus = NotesSyncStatus.PENDING_UPDATE)
        )
        fakeApi.notesToReturn = listOf(dto(id = 5))

        assertEquals("mine", repository.getNote(accountA, 5).getOrThrow().content)
    }

    private fun draft(content: String, title: String = "T", category: String = "") = NoteDraft(title, content, category)

    @Test
    fun `saving only writes what the user changed`() = runTest {
        // The category was changed on the web while the text was being typed.
        fakeDao.upsertNote(entity(id = 5, accountId = accountAId, title = "T", content = "v1", category = "new"))

        repository.saveDraft(accountA, 5, draft("v2", category = "old"), draft("v1", category = "old"))

        val row = fakeDao.stored.single { it.id == 5 }
        assertEquals("new", row.category)
        assertEquals("v2", row.content)
        assertEquals("content", row.pendingFields)
    }

    // ==================== A list that was on its way ====================

    @Test
    fun `a list requested before saving does not overwrite what was saved and uploaded meanwhile`() = runTest {
        val old = entity(id = 5, accountId = accountAId, content = "v1", etag = "e1")
        fakeDao.upsertNote(old)
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "e1"))
        fakeApi.beforeList = { fakeDao.upsertNote(old.copy(content = "v2", etag = "e2", baseEtag = "e2")) }

        repository.getNotes(accountA)

        assertEquals("v2", fakeDao.stored.single().content)
    }

    @Test
    fun `a list requested before creating a note does not delete it`() = runTest {
        fakeApi.notesToReturn = emptyList()
        fakeApi.beforeList = { fakeDao.upsertNote(entity(id = 700, accountId = accountAId, content = "just uploaded")) }

        repository.getNotes(accountA)

        assertEquals(listOf(700), fakeDao.stored.map { it.id })
    }

    @Test
    fun `a list requested before deleting a note does not bring it back`() = runTest {
        fakeDao.upsertNote(entity(id = 5, accountId = accountAId))
        fakeApi.notesToReturn = listOf(dto(id = 5))
        fakeApi.beforeList = { fakeDao.deleteNote(5, accountAId) }

        repository.getNotes(accountA)

        assertTrue(fakeDao.stored.isEmpty())
    }

    @Test
    fun `keeping both does not lose mine when the network fails`() = runTest {
        fakeDao.upsertNote(
            entity(id = 5, accountId = accountAId, title = "T", content = "mine", syncStatus = NotesSyncStatus.CONFLICT)
        )
        fakeApi.notesToReturn = listOf(dto(id = 5))
        fakeApi.throwOnCreate = RuntimeException("no network")

        repository.resolveConflict(accountA, 5, NoteConflictResolution.KEEP_BOTH)

        assertEquals(setOf("mine", "content 5"), fakeDao.stored.map { it.content }.toSet())
        assertEquals(NotesSyncStatus.PENDING_CREATE, fakeDao.stored.single { it.content == "mine" }.syncStatus)
    }

    // ==================== An in-flight PUT is not cut ====================

    @Test
    fun updateNote_cancelledWhileThePutIsInFlight_stillMarksTheNoteSynced() = runTest {
        // Autosave is cancelled when "save" is pressed: a PUT cut halfway would leave the note PENDING_UPDATE
        // with nobody to upload it.
        fakeDao.upsertNote(entity(id = 9, accountId = accountAId, etag = "e9"))
        fakeApi.updateGate = kotlinx.coroutines.CompletableDeferred()

        val job = launch { repository.updateNote(accountA, 9, title = null, content = null, category = "QAcat", favorite = null) }
        testScheduler.advanceUntilIdle()
        job.cancel()
        fakeApi.updateGate!!.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(1, fakeApi.updateCalls.size)
        assertEquals(NotesSyncStatus.SYNCED, fakeDao.stored.single { it.id == 9 }.syncStatus)
    }

    // ==================== Conflict on a note deleted on the server ====================
    // The three options of the tray request the remote version: if the note has been deleted on the web, the
    // 404 must not take them down, or the conflict could never be resolved.

    private suspend fun conflictOnDeletedNote() {
        fakeDao.upsertNote(entity(id = 7, accountId = accountAId, title = "QA_Borrada", syncStatus = NotesSyncStatus.CONFLICT))
        fakeApi.notesToReturn = emptyList() // the server no longer has it
    }

    @Test
    fun resolveConflict_keepRemote_onServerDeletedNote_dropsLocalCopy() = runTest {
        conflictOnDeletedNote()

        val result = repository.resolveConflict(accountA, 7, NoteConflictResolution.KEEP_REMOTE)

        assertTrue(result.isSuccess, "keeping the server's is keeping no note, not an error")
        assertTrue(fakeDao.stored.none { it.id == 7 })
        assertTrue(fakeApi.createdTitles.isEmpty())
    }

    @Test
    fun resolveConflict_keepLocal_onServerDeletedNote_recreatesIt() = runTest {
        conflictOnDeletedNote()

        val result = repository.resolveConflict(accountA, 7, NoteConflictResolution.KEEP_LOCAL)

        assertTrue(result.isSuccess)
        assertEquals(listOf("QA_Borrada"), fakeApi.createdTitles)
        assertTrue(fakeDao.stored.none { it.id == 7 }, "the old row cannot stay in CONFLICT")
        assertEquals(NotesSyncStatus.SYNCED, fakeDao.stored.single { it.id == 100 }.syncStatus)
    }

    @Test
    fun resolveConflict_keepLocal_onLiveNote_doesNotRecreate() = runTest {
        // The negative pair: with the note alive on the server, no new one is created.
        fakeDao.upsertNote(entity(id = 7, accountId = accountAId, title = "QA_Viva", syncStatus = NotesSyncStatus.CONFLICT))
        fakeApi.notesToReturn = listOf(dto(id = 7))

        val result = repository.resolveConflict(accountA, 7, NoteConflictResolution.KEEP_LOCAL)

        assertTrue(result.isSuccess)
        assertTrue(fakeApi.createdTitles.isEmpty())
        assertTrue(fakeDao.stored.any { it.id == 7 })
    }

    private fun dto(
        id: Int,
        category: String = "",
        etag: String = "e$id",
        readonly: Boolean = false
    ) = NoteDTO(
        id = id,
        title = "Note $id",
        content = "content $id",
        category = category,
        etag = etag,
        readonly = readonly
    )

    private fun entity(
        id: Int,
        accountId: String,
        title: String = "Note $id",
        content: String = "content $id",
        category: String = "",
        etag: String = "",
        baseEtag: String = etag,
        syncStatus: NotesSyncStatus = NotesSyncStatus.SYNCED
    ) = NoteEntity(
        id = id,
        title = title,
        content = content,
        category = category,
        favorite = false,
        modified = 0,
        readonly = false,
        etag = etag,
        accountId = accountId,
        syncStatus = syncStatus,
        baseEtag = baseEtag
    )
}

// =============================================================================
// Fakes (same hand-rolled style as NewsRepositoryImplTest)
// =============================================================================

internal data class GetNotesCall(val category: String?, val ifNoneMatch: String?)
internal data class UpdateNoteCall(
    val id: Int,
    val ifMatch: String?,
    val content: String? = null,
    val title: String? = null,
    val category: String? = null,
    val favorite: Boolean? = null
)

internal class FakeNotesApi : NotesApi {

    override var lastNotesEtag: String? = null

    var notesToReturn: List<NoteDTO> = emptyList()

    /** ETag the server "returns" on a successful getNotes (captured by the repo). */
    var etagToReturn: String? = null
    var throwOnGetNotes: Exception? = null
    var throwOnUpdate: Exception? = null
    var throwOnCreate: Exception? = null
    var throwOnDelete: Exception? = null
    /** If set, the PUT stays in flight until it is completed. */
    var updateGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    /** What happens on the device while the request is in flight. */
    var beforeCreate: (suspend () -> Unit)? = null
    var beforeList: (suspend () -> Unit)? = null
    var beforeUpdate: (suspend () -> Unit)? = null

    /**
     * With this set the fake behaves like the Notes server with PUTs: an `If-Match` different from
     * the current etag is a 412, and a good one applies ONLY the fields that arrive (the Notes PUT is
     * partial) on top of the note in [notesToReturn] and changes its etag.
     */
    var currentEtagOnServer: String? = null

    val getNotesCalls = mutableListOf<GetNotesCall>()
    /** Titles POSTed, to be able to assert that NOTHING was created. */
    val createdTitles = mutableListOf<String>()
    val updateCalls = mutableListOf<UpdateNoteCall>()
    val deletedIds = mutableListOf<Int>()

    override suspend fun getNotes(
        category: String?,
        exclude: String,
        pruneBefore: Long?,
        chunkSize: Int?,
        chunkCursor: String?,
        ifNoneMatch: String?
    ): List<NoteDTO> {
        getNotesCalls.add(GetNotesCall(category, ifNoneMatch))
        throwOnGetNotes?.let { throw it }
        beforeList?.invoke()
        lastNotesEtag = etagToReturn
        return if (category != null) notesToReturn.filter { it.category == category } else notesToReturn
    }

    override suspend fun getNote(id: Int, exclude: String): NoteDTO =
        // Like the server: a note that is not there is a 404, not just any exception.
        notesToReturn.firstOrNull { it.id == id } ?: throw HttpException(404, "Not Found")

    override suspend fun createNote(
        title: String,
        content: String,
        category: String,
        favorite: Boolean
    ): NoteDTO {
        throwOnCreate?.let { throw it }
        beforeCreate?.invoke()
        createdTitles.add(title)
        return NoteDTO(
            id = 100,
            title = title,
            content = content,
            category = category,
            favorite = favorite,
            etag = "created-etag"
        )
    }

    override suspend fun updateNote(
        id: Int,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?,
        ifMatch: String?
    ): NoteDTO {
        updateCalls.add(UpdateNoteCall(id, ifMatch, content, title, category, favorite))
        beforeUpdate?.invoke()
        throwOnUpdate?.let { throw it }
        updateGate?.let { it.await() }
        currentEtagOnServer?.let { currentEtag ->
            if (ifMatch != null && ifMatch != currentEtag) throw HttpException(412, "Precondition Failed")
            val actual = notesToReturn.first { it.id == id }
            val updated = actual.copy(
                title = title ?: actual.title,
                content = content ?: actual.content,
                category = category ?: actual.category,
                favorite = favorite ?: actual.favorite,
                etag = "$currentEtag+"
            )
            notesToReturn = notesToReturn.map { if (it.id == id) updated else it }
            currentEtagOnServer = updated.etag
            return updated
        }
        return NoteDTO(
            id = id,
            title = title ?: "Note $id",
            content = content ?: "content $id",
            category = category ?: "",
            favorite = favorite ?: false,
            etag = "updated-etag"
        )
    }

    override suspend fun deleteNote(id: Int) {
        throwOnDelete?.let { throw it }
        deletedIds.add(id)
    }
}


internal class FakeNoteDao : NoteDao {

    val stored = mutableListOf<NoteEntity>()

    override suspend fun deleteNotesByIds(accountId: String, ids: List<Int>) {
        stored.removeAll { it.accountId == accountId && it.id in ids }
    }

    override suspend fun getAllNotes(accountId: String): List<NoteEntity> =
        stored.filter { it.accountId == accountId }

    override suspend fun getNoteById(noteId: Int, accountId: String): NoteEntity? =
        stored.firstOrNull { it.id == noteId && it.accountId == accountId }

    override suspend fun upsertNotes(notes: List<NoteEntity>) {
        notes.forEach { upsertNote(it) }
    }

    override suspend fun upsertNote(note: NoteEntity) {
        // Mirrors Room's @Upsert keyed on the primary key (id)
        stored.removeAll { it.id == note.id }
        stored.add(note)
    }

    override suspend fun deleteNote(noteId: Int, accountId: String) {
        stored.removeAll { it.id == noteId && it.accountId == accountId }
    }

    override suspend fun deleteAll() {
        stored.clear()
    }

    // ── Offline-first ──

    override fun observeVisibleNotes(accountId: String): Flow<List<NoteEntity>> =
        flowOf(stored.filter { it.accountId == accountId && it.syncStatus != NotesSyncStatus.PENDING_DELETE })

    override suspend fun getPendingNotes(accountId: String): List<NoteEntity> =
        stored.filter {
            it.accountId == accountId && it.syncStatus in setOf(
                NotesSyncStatus.PENDING_CREATE,
                NotesSyncStatus.PENDING_UPDATE,
                NotesSyncStatus.PENDING_DELETE
            )
        }

    override fun observePendingSyncCount(accountId: String): Flow<Int> =
        flowOf(getPendingNotesSnapshot(accountId).size)

    override fun observePendingNoteIds(accountId: String): Flow<List<Int>> =
        flowOf(
            getPendingNotesSnapshot(accountId)
                .filter { it.syncStatus != NotesSyncStatus.PENDING_DELETE }
                .map { it.id }
        )

    private fun getPendingNotesSnapshot(accountId: String) =
        stored.filter {
            it.accountId == accountId && it.syncStatus in setOf(
                NotesSyncStatus.PENDING_CREATE,
                NotesSyncStatus.PENDING_UPDATE,
                NotesSyncStatus.PENDING_DELETE
            )
        }

    override fun observeConflicts(accountId: String): Flow<List<NoteEntity>> =
        flowOf(stored.filter { it.accountId == accountId && it.syncStatus == NotesSyncStatus.CONFLICT })

    override suspend fun markPostSent(noteId: Int, accountId: String, content: String) {
        getNoteById(noteId, accountId)?.let { upsertNote(it.copy(postAttempted = true, sentContent = content)) }
    }

    override suspend fun markPostNotSent(noteId: Int, accountId: String) {
        getNoteById(noteId, accountId)?.let { upsertNote(it.copy(postAttempted = false, sentContent = null)) }
    }

    override suspend fun rebaseNewerEdit(noteId: Int, accountId: String, etag: String, pushedLocalModified: Long) {
        getNoteById(noteId, accountId)
            ?.takeIf { it.syncStatus == NotesSyncStatus.PENDING_UPDATE && it.localModified > pushedLocalModified }
            ?.let { upsertNote(it.copy(etag = etag, baseEtag = etag)) }
    }

    override suspend fun markNoteAsSynced(
        noteId: Int,
        accountId: String,
        etag: String,
        modified: Long,
        pushedLocalModified: Long
    ) {
        val note = stored.firstOrNull { it.id == noteId && it.accountId == accountId } ?: return
        // Guard: a newer offline edit advanced localModified → leave it PENDING for re-push.
        if (note.localModified > pushedLocalModified) return
        upsertNote(
            note.copy(
                syncStatus = NotesSyncStatus.SYNCED,
                etag = etag,
                baseEtag = etag,
                modified = modified,
                localModified = 0,
                pendingFields = null,
                conflictRemoteContent = null,
                conflictRemoteEtag = null
            )
        )
    }

    override suspend fun markNoteConflict(noteId: Int, accountId: String, remoteContent: String?, remoteEtag: String?) {
        val note = stored.firstOrNull { it.id == noteId && it.accountId == accountId } ?: return
        upsertNote(
            note.copy(
                syncStatus = NotesSyncStatus.CONFLICT,
                conflictRemoteContent = remoteContent,
                conflictRemoteEtag = remoteEtag
            )
        )
    }
}
