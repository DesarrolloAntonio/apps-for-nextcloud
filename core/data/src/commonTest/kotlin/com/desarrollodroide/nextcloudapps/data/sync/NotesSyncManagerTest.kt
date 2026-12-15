package com.desarrollodroide.nextcloudapps.data.sync

import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.CompletableDeferred
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNoteDao
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNotesApi
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The Notes upload queue.
 *
 * Reuses the fakes of `NotesRepositoryImplTest` (same module, `internal`) so there are not two
 * fake `NoteDao`s that drift apart over time.
 */
class NotesSyncManagerTest {

    private val account = NextcloudAccount(
        id = "alice@https://cloud.test.com",
        serverUrl = "https://cloud.test.com",
        username = "alice",
        displayName = "Alice",
        appPassword = "pw"
    )
    private val accountId = "alice@https://cloud.test.com"

    private val api = FakeNotesApi()
    private val dao = FakeNoteDao()
    private val syncManager = NotesSyncManager(api, dao)

    @Test
    fun `a note deleted on the server and edited here is RECREATED - it is not lost`() = runTest {
        // Someone deletes the note from the web while it is being edited on the phone, so the PUT gets a 404.
        // Left in PENDING_UPDATE, the row would never drain and nobody would be told.
        dao.upsertNote(pending(id = 7, text = "what I wrote"))
        api.throwOnUpdate = HttpException(404, "Not found")

        val result = syncManager.pushPending(account)

        assertTrue(result.isSuccess)
        // The old row goes away and the new one appears with the id the server returned.
        assertNull(dao.stored.firstOrNull { it.id == 7 }, "the row with the old id should not remain")
        val recreated = dao.stored.single { it.accountId == accountId }
        assertEquals("what I wrote", recreated.content, "the user's text has to survive")
        assertEquals(NotesSyncStatus.SYNCED, recreated.syncStatus)
    }

    @Test
    fun `what is written while a new note is being uploaded is uploaded next`() = runTest {
        dao.upsertNote(pending(id = -5, text = "first").copy(syncStatus = NotesSyncStatus.PENDING_CREATE, postAttempted = false, localModified = 10))
        api.beforeCreate = {
            dao.upsertNote(dao.stored.single { it.id == -5 }.copy(content = "first and second", localModified = 11))
        }

        syncManager.pushPending(account)

        val row = dao.stored.single()
        assertTrue(row.id > 0)
        assertEquals("first and second", row.content)
        assertEquals(NotesSyncStatus.PENDING_UPDATE, row.syncStatus)
    }

    @Test
    fun `a note deleted while it was being uploaded does not come back`() = runTest {
        dao.upsertNote(pending(id = -5, text = "first").copy(syncStatus = NotesSyncStatus.PENDING_CREATE, postAttempted = false))
        api.beforeCreate = { dao.deleteNote(-5, accountId) }

        syncManager.pushPending(account)

        assertEquals(NotesSyncStatus.PENDING_DELETE, dao.stored.single().syncStatus)
    }

    @Test
    fun `what is written while an edit is going up is not a conflict with ourselves`() = runTest {
        dao.upsertNote(pending(id = 7, text = "v1").copy(localModified = 10))
        api.beforeUpdate = {
            dao.upsertNote(dao.stored.single { it.id == 7 }.copy(content = "v2", localModified = 11))
        }

        syncManager.pushPending(account)

        val row = dao.stored.single { it.id == 7 }
        assertEquals("v2", row.content)
        assertEquals(NotesSyncStatus.PENDING_UPDATE, row.syncStatus)
        assertEquals(row.etag, row.baseEtag)
        assertTrue(row.baseEtag != "e7", "the next upload has to start from the etag of this one")
    }

    @Test
    fun `what is saved while another upload is running does not wait for the next time`() = runTest {
        dao.upsertNote(pending(id = 7, text = "v1").copy(localModified = 10))
        val network = CompletableDeferred<Unit>()
        api.updateGate = network
        val first = launch { syncManager.pushPending(account) }
        testScheduler.advanceUntilIdle()

        dao.upsertNote(dao.stored.single { it.id == 7 }.copy(content = "v2", localModified = 11))
        val second = launch { syncManager.pushPending(account) }
        testScheduler.advanceUntilIdle()
        network.complete(Unit)
        listOf(first, second).joinAll()

        assertEquals(listOf("v1", "v2"), api.updateCalls.map { it.content })
        assertEquals(NotesSyncStatus.SYNCED, dao.stored.single { it.id == 7 }.syncStatus)
    }

    @Test
    fun `an edit that the server does not allow does not stay queued forever`() = runTest {
        dao.upsertNote(pending(id = 7, text = "mine"))
        api.throwOnUpdate = HttpException(403, "Forbidden")
        api.notesToReturn = listOf(NoteDTO(id = 7, title = "T", content = "theirs", category = "", etag = "e8"))

        syncManager.pushPending(account)

        val row = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.SYNCED, row.syncStatus)
        assertTrue(row.readonly)
    }

    @Test
    fun `if the recreation also fails - the pending stays to retry`() = runTest {
        // The negative pair: without this, "it is recreated" would pass just the same with code that
        // deleted the row no matter what. If the server is not there, what was written is NOT touched.
        dao.upsertNote(pending(id = 7, text = "what I wrote"))
        api.throwOnUpdate = HttpException(404, "Not found")
        api.throwOnCreate = RuntimeException("no network")

        syncManager.pushPending(account)

        val stillThere = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.PENDING_UPDATE, stillThere.syncStatus)
        assertEquals("what I wrote", stillThere.content)
    }

    @Test
    fun `a star on a note deleted on the server does NOT resurrect it`() = runTest {
        // A star set offline on a note that is deleted from elsewhere. Deleting was deliberate and a mark does
        // not undo it: the 404 must not recreate the note.
        dao.upsertNote(pending(id = 7, text = "whatever").copy(favorite = true, pendingFields = "favorite"))
        api.throwOnUpdate = HttpException(404, "Not found")

        val result = syncManager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue(dao.stored.none { it.accountId == accountId }, "the note has to go from here too")
    }

    @Test
    fun `category and star together do not resurrect the note either`() = runTest {
        dao.upsertNote(pending(id = 7, text = "whatever").copy(pendingFields = "category,favorite"))
        api.throwOnUpdate = HttpException(404, "Not found")

        syncManager.pushPending(account)

        assertTrue(dao.stored.none { it.accountId == accountId })
    }

    @Test
    fun `negative pair - if the text also changed - it is recreated`() = runTest {
        dao.upsertNote(pending(id = 7, text = "what I wrote").copy(pendingFields = "content,favorite"))
        api.throwOnUpdate = HttpException(404, "Not found")

        syncManager.pushPending(account)

        val recreated = dao.stored.single { it.accountId == accountId }
        assertEquals("what I wrote", recreated.content)
        assertEquals(NotesSyncStatus.SYNCED, recreated.syncStatus)
    }

    @Test
    fun `a 404 on DELETE simply finishes deleting here`() = runTest {
        // The contrast with the 404 on update: when deleting, a 404 means "already done"; when updating, it
        // means "your text is left with nowhere to go".
        dao.upsertNote(
            pending(id = 9, text = "whatever").copy(syncStatus = NotesSyncStatus.PENDING_DELETE)
        )
        api.throwOnDelete = HttpException(404, "Not found")

        syncManager.pushPending(account)

        assertTrue(dao.stored.none { it.id == 9 })
    }

    @Test
    fun `a note shared without write permission is marked read-only - not as a conflict`() = runTest {
        // A note shared with read permission answers the PUT with the SAME 412 as a real conflict. Parked in
        // CONFLICT, its "Keep mine" could never work —the server will always reject the PUT— and the sheet
        // would reappear on every sync.
        dao.upsertNote(pending(id = 7, text = "what I wrote"))
        api.notesToReturn = listOf(remoteDto(id = 7, text = "what is on the server", readOnly = true))
        api.throwOnUpdate = HttpException(412, "Precondition Failed")

        syncManager.pushPending(account)

        val row = dao.stored.single { it.id == 7 }
        assertTrue(row.readonly, "the note has to end up marked read-only")
        assertEquals(NotesSyncStatus.SYNCED, row.syncStatus, "it cannot stay retrying or in CONFLICT")
        assertEquals("what is on the server", row.content, "the server rules: it cannot be written here")
        assertNull(row.conflictRemoteContent, "it is not a conflict: there is nothing to resolve")
    }

    @Test
    fun `a real conflict still stops at CONFLICT`() = runTest {
        // The negative pair: without this, "marked read-only" would pass just the same with code that swallowed
        // ALL the 412s and left the user unaware that they lost their text.
        dao.upsertNote(pending(id = 7, text = "what I wrote"))
        api.notesToReturn = listOf(remoteDto(id = 7, text = "what the other person wrote", readOnly = false))
        api.throwOnUpdate = HttpException(412, "Precondition Failed")

        syncManager.pushPending(account)

        val row = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.CONFLICT, row.syncStatus)
        assertEquals("what I wrote", row.content, "what was written here is not touched until the user chooses")
        assertEquals("what the other person wrote", row.conflictRemoteContent)
        assertTrue(!row.readonly)
    }

    @Test
    fun `a 412 with the server version unreadable is not presented as a conflict`() = runTest {
        // The GET of the note fails right after the 412. Parked in CONFLICT, the tray would show a conflict
        // against nothing and "Keep theirs" would leave the note blank. Without the remote version there is
        // nothing to decide: it stays pending and the next drain resolves it with data.
        dao.upsertNote(pending(id = 7, text = "what I wrote"))
        api.notesToReturn = emptyList()                       // the note's GET fails
        api.throwOnUpdate = HttpException(412, "Precondition Failed")

        syncManager.pushPending(account)

        val row = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.PENDING_UPDATE, row.syncStatus)
        assertNull(row.conflictRemoteContent)
        assertEquals("what I wrote", row.content)
    }

    @Test
    fun `a category changed offline uploads even if someone else marked it favorite`() = runTest {
        // The category is changed offline and, meanwhile, someone marks the note favorite from the web, which
        // changes its etag. On drain the PUT gets a 412 and the server content matches ours, but that does not
        // mean it is uploaded: the category would never be sent and the next refresh would bring back the old
        // one.
        dao.upsertNote(pending(id = 7, text = "same").copy(category = "QA_Off", pendingFields = "category"))
        api.notesToReturn = listOf(remoteDto(id = 7, text = "same", readOnly = false).copy(favorite = true))
        api.currentEtagOnServer = "server-7"

        syncManager.pushPending(account)

        val server = api.notesToReturn.single()
        assertEquals("QA_Off", server.category, "the category has to reach the server")
        assertEquals(true, server.favorite, "and what the other person marked stays")
        val row = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.SYNCED, row.syncStatus)
        assertEquals("QA_Off", row.category)
        assertEquals(true, row.favorite)
    }

    @Test
    fun `with the fields recorded - a content conflict still stops at CONFLICT`() = runTest {
        // The pair: the resend is only for what is not the text. If it is the content that collided,
        // nothing is resent —it would overwrite what the other person wrote— and the user decides.
        dao.upsertNote(pending(id = 7, text = "what I wrote").copy(pendingFields = "content"))
        api.notesToReturn = listOf(remoteDto(id = 7, text = "what the other person wrote", readOnly = false))
        api.currentEtagOnServer = "server-7"

        syncManager.pushPending(account)

        assertEquals(1, api.updateCalls.size, "no resending on top of the other person's text")
        assertEquals("what the other person wrote", api.notesToReturn.single().content)
        val row = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.CONFLICT, row.syncStatus)
        assertEquals("what I wrote", row.content)
    }

    @Test
    fun `when draining only the touched fields are sent`() = runTest {
        // Same as for Bookmarks: sending the whole row only overwrites nothing thanks to If-Match;
        // sending what was touched is what does not depend on it.
        dao.upsertNote(pending(id = 7, text = "same").copy(category = "QA_Off", pendingFields = "category"))
        api.notesToReturn = listOf(remoteDto(id = 7, text = "same", readOnly = false))
        api.currentEtagOnServer = "e7"

        syncManager.pushPending(account)

        val put = api.updateCalls.single()
        assertEquals("QA_Off", put.category)
        assertNull(put.content)
        assertNull(put.favorite)
        assertNull(put.title)
    }

    @Test
    fun `a note created whose response was lost is ADOPTED even if the draft changed`() = runTest {
        // The POST reached the server but the response did not come back, so the row keeps its temporary id.
        // Meanwhile autosave keeps writing, so the local content is NO LONGER that of the server copy.
        // Requiring the content to match would create the note again, and the server would rename it to "QA_MD
        // (2)".
        dao.upsertNote(pending(id = -7, text = "v2, now with the body").copy(
            title = "QA_MD",
            syncStatus = NotesSyncStatus.PENDING_CREATE
        ))
        api.notesToReturn = listOf(remoteDto(id = 5110, text = "", readOnly = false).copy(title = "QA_MD"))

        syncManager.pushPending(account)

        assertTrue(api.createdTitles.isEmpty(), "it cannot be created again: it is already on the server")
        assertNull(dao.stored.firstOrNull { it.id == -7 }, "the temporary row is replaced")
        val row = dao.stored.single { it.accountId == accountId }
        assertEquals(5110, row.id, "it adopts the id the server had already given it")
        assertEquals("v2, now with the body", row.content, "and the last thing the user wrote wins")
        assertEquals(NotesSyncStatus.SYNCED, row.syncStatus)
        assertEquals(listOf(5110), api.updateCalls.map { it.id }, "the old copy is updated")
    }

    @Test
    fun `if the server has no note with that title - it is really created`() = runTest {
        // The negative pair: without this, "it is not duplicated" would pass just the same with code that
        // never created anything and silently lost every note written offline.
        dao.upsertNote(pending(id = -7, text = "new note").copy(
            title = "QA_Otra",
            syncStatus = NotesSyncStatus.PENDING_CREATE
        ))
        api.notesToReturn = listOf(remoteDto(id = 5110, text = "", readOnly = false).copy(title = "QA_MD"))

        syncManager.pushPending(account)

        assertEquals(listOf("QA_Otra"), api.createdTitles)
        assertEquals(NotesSyncStatus.SYNCED, dao.stored.single { it.accountId == accountId }.syncStatus)
    }

    @Test
    fun `a note written offline does not adopt the note someone else created with the same title`() = runTest {
        // "QA_Twin" is created offline and, meanwhile, someone creates another "QA_Twin" from the web. If the
        // POST never went out, the server's note cannot be ours: adopting it by title would overwrite its text
        // with the phone's.
        dao.upsertNote(
            pending(id = -8, text = "text from the phone").copy(
                title = "QA_Twin",
                syncStatus = NotesSyncStatus.PENDING_CREATE,
                postAttempted = false
            )
        )
        api.notesToReturn = listOf(
            remoteDto(id = 5176, text = "text from the web", readOnly = false).copy(title = "QA_Twin")
        )

        syncManager.pushPending(account)

        assertEquals(listOf("QA_Twin"), api.createdTitles, "it has to be created: the server renames the clash")
        assertTrue(api.updateCalls.isEmpty(), "and the other person's note is not touched")
    }

    @Test
    fun `a note whose POST is going out from the repository is not uploaded again`() = runTest {
        // InFlightCreates. The repository inserts the temporary row and does its POST: if the drain runs in
        // that gap (WorkManager on a network change) and uploads it too, the server ends up with "Title" and
        // "Title (2)".
        dao.upsertNote(pending(id = -50, text = "compartido").copy(syncStatus = NotesSyncStatus.PENDING_CREATE))

        InFlightCreates.track(InFlightCreates.NOTES, -50) { syncManager.pushPending(account) }

        assertTrue(api.createdTitles.isEmpty(), "the drain cannot POST the one that is already going out")
        assertEquals(NotesSyncStatus.PENDING_CREATE, dao.stored.single { it.id == -50 }.syncStatus)
    }

    @Test
    fun `with no POST in flight - the pending note is uploaded as usual`() = runTest {
        // The negative pair: without this, the previous one would pass with a drain that uploaded nothing.
        dao.upsertNote(pending(id = -50, text = "compartido").copy(syncStatus = NotesSyncStatus.PENDING_CREATE))

        syncManager.pushPending(account)

        assertEquals(listOf("Note -50"), api.createdTitles)
        assertTrue(dao.stored.none { it.id == -50 })
    }

    private fun remoteDto(id: Int, text: String, readOnly: Boolean) = NoteDTO(
        id = id,
        title = "Note $id",
        content = text,
        category = "",
        favorite = false,
        readonly = readOnly,
        etag = "server-$id"
    )

    private fun pending(id: Int, text: String) = NoteEntity(
        id = id,
        title = "Note $id",
        content = text,
        category = "",
        favorite = false,
        modified = 0,
        readonly = false,
        etag = "e$id",
        accountId = accountId,
        syncStatus = NotesSyncStatus.PENDING_UPDATE,
        baseEtag = "e$id",
        // By default, the POST did go out; this is the case of the twin adoption.
        postAttempted = true
    )
}
