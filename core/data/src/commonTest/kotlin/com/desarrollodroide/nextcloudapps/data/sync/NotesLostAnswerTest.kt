package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNoteDao
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepositoryImpl
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Notes against a server that behaves like the real one when an answer is lost, when somebody else writes at the same
 * time or when the user goes on while a request is out. [NotesChaosTest] found them; here they are one by one.
 */
class NotesLostAnswerTest {

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")

    // The app remembers in memory which id each note was given, so every test has its own.
    private val server = FakeNotesServer(lastId = firstId.also { firstId += 100 })
    private val dao = FakeNoteDao()
    private val guard = SignOutGuard()
    private val repository = NotesRepositoryImpl(server, dao, guard)
    private val sync = NotesSyncManager(server, dao, guard)

    /** The next request that starts with [request] is done, but its answer does not come back. */
    private fun loseAnswerOf(request: String, error: Exception = HttpException(504, "Gateway Timeout")) {
        server.afterwards = { if (it.startsWith(request)) { server.afterwards = {}; throw error } }
    }

    private fun whenDone(request: String, block: suspend () -> Unit) {
        server.afterwards = { if (it.startsWith(request)) { server.afterwards = {}; block() } }
    }

    private suspend fun sync() {
        sync.pushPending(account).getOrThrow()
        repository.getNotes(account).getOrThrow()
    }

    private suspend fun write(title: String, content: String) =
        repository.saveDraft(account, null, NoteDraft(title, content, ""), opened = null).getOrThrow().id

    private suspend fun edit(id: Int, from: NoteDraft, to: NoteDraft) =
        repository.saveDraft(account, id, to, from).getOrThrow()

    private fun texts() = server.all().map { it.content }

    @Test
    fun `a connection that breaks after a new note went up does not create it twice`() = runTest {
        val broken = listOf(
            "Connection reset", "Software caused connection abort", "unexpected end of stream on Connection{c:443}",
            "SSL: Read error: I/O error during system call, Connection reset by peer",
            "Error Domain=NSURLErrorDomain Code=-1005", "Error Domain=NSURLErrorDomain Code=-1009"
        )
        for (message in broken) {
            write("n", message)
            loseAnswerOf("POST", RuntimeException(message))
            sync.pushPending(account)
            sync()
        }

        assertEquals(broken, texts())
    }

    @Test
    fun `a list that arrives before finding a new note that went up does not make it twice`() = runTest {
        write("n", "text")
        loseAnswerOf("POST")

        sync()

        assertEquals(1, repository.observeNotes(account).first().size, "the list shows it once")
        sync()
        assertEquals(listOf("text"), texts())
        assertEquals(server.all().map { it.id }, dao.stored.map { it.id })
    }

    @Test
    fun `an empty note whose title the server changes is not created twice either`() = runTest {
        repository.saveDraft(account, null, NoteDraft("a/b: c?", "", " work /"), opened = null)
        loseAnswerOf("POST")

        sync()
        sync()

        assertEquals(listOf("ab c"), server.all().map { it.title })
    }

    @Test
    fun `a note is not deleted on the server without knowing for sure that it is ours`() = runTest {
        // It never arrived. Tired of waiting, the user wrote it again on the web and deleted it here.
        val titles = listOf(
            "" to "New note", "a" to "b", "Report (2023)" to "Report (2024)", "Week (12)" to "Week (13)"
        )
        for ((written, there) in titles) {
            val text = if (there == "Report (2024)") "" else "text of $there"
            val id = write(written, text)
            server.before = { if (it.startsWith("POST")) { server.before = {}; throw HttpException(504, "Timeout") } }
            sync.pushPending(account)
            if (written == "a") edit(id, NoteDraft("a", text, ""), NoteDraft("b", text, ""))
            server.add(there, text)

            repository.deleteNote(account, id)
            sync()
        }

        assertEquals(titles.map { it.second }, server.all().map { it.title })
        assertEquals(server.all().map { it.id }.toSet(), dao.stored.map { it.id }.toSet())
    }

    @Test
    fun `two notes with the same text keep each one its title and what is written in it`() = runTest {
        val a = write("A", "same")
        loseAnswerOf("POST")
        sync.pushPending(account)
        val b = write("B", "same")
        server.before = { if (it == "GET list") throw HttpException(503, "Busy") }
        loseAnswerOf("POST")
        sync.pushPending(account)
        server.before = {}
        edit(a, NoteDraft("A", "same", ""), NoteDraft("A", "same, and more", ""))
        edit(b, NoteDraft("B", "same", ""), NoteDraft("B", "same, and less", ""))

        sync()

        assertEquals(
            setOf("A" to "same, and more", "B" to "same, and less"),
            server.all().map { it.title to it.content }.toSet()
        )
    }

    @Test
    fun `a note of somebody else with the same text does not take the place of ours`() = runTest {
        write("ours", "same")
        server.before = { if (it.startsWith("POST")) { server.before = {}; throw HttpException(504, "Timeout") } }
        sync.pushPending(account)
        server.add("theirs", "same")

        sync()

        assertEquals(setOf("ours", "theirs"), server.all().map { it.title }.toSet())
        assertEquals(setOf("ours", "theirs"), dao.stored.map { it.title }.toSet())
    }

    @Test
    fun `a note deleted while its text goes up stays deleted`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "v2", ""))
        whenDone("PUT") {
            server.before = { server.before = {}; throw RuntimeException("Failed to connect") }
            repository.deleteNote(account, note.id)
        }

        sync.pushPending(account)

        assertEquals(NotesSyncStatus.PENDING_DELETE, dao.stored.single().syncStatus)
        sync()
        assertEquals(emptyList(), texts())
    }

    @Test
    fun `a note deleted while its conflict is looked at stays deleted`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "mine", ""))
        server.change(note.id) { it.copy(content = "theirs") }
        whenDone("GET ${note.id}") {
            server.before = { server.before = {}; throw RuntimeException("Failed to connect") }
            repository.deleteNote(account, note.id)
        }

        sync.pushPending(account)

        assertEquals(NotesSyncStatus.PENDING_DELETE, dao.stored.single().syncStatus)
    }

    @Test
    fun `what is typed while a title is resent does not replace what somebody else wrote`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("mine", "v1", ""))
        server.change(note.id) { it.copy(content = "theirs") }
        whenDone("GET ${note.id}") { edit(note.id, NoteDraft("mine", "v1", ""), NoteDraft("mine", "v2", "")) }

        sync()
        sync()

        assertEquals(listOf("theirs"), texts())
        val conflict = repository.observeConflicts(account).first().single()
        assertEquals("v2" to "theirs", conflict.note.content to conflict.remoteContent)
    }

    @Test
    fun `a change that had already gone up brings what somebody else wrote`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("mine", "v1", ""))
        loseAnswerOf("PUT")
        sync.pushPending(account)
        server.change(note.id) { it.copy(content = "theirs", favorite = true) }

        sync.pushPending(account)

        val row = dao.stored.single()
        assertEquals(Triple("mine", "theirs", true), Triple(row.title, row.content, row.favorite))
    }

    @Test
    fun `a note deleted elsewhere and written here is created again only once`() = runTest {
        val note = server.add("n", "v1")
        sync()
        val id = edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "v2", "")).id
        server.remove(note.id)
        loseAnswerOf("POST")
        sync.pushPending(account)

        sync()

        assertEquals(listOf("v2"), texts())
        assertEquals(server.all().single().id, repository.uploadedNoteId(id), "an open editor can follow it")
    }

    @Test
    fun `keeping mine when the note is gone creates it only once`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "mine", ""))
        server.change(note.id) { it.copy(content = "theirs") }
        sync.pushPending(account)
        server.remove(note.id)
        loseAnswerOf("POST")

        repeat(2) {
            repository.observeConflicts(account).first().forEach {
                repository.resolveConflict(account, it.note.id, NoteConflictResolution.KEEP_LOCAL)
            }
            sync.pushPending(account)
        }
        sync()

        assertEquals(listOf("mine"), texts())
    }

    @Test
    fun `keeping both after keeping mine got no answer does not make mine twice`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "mine", ""))
        server.change(note.id) { it.copy(content = "theirs") }
        sync.pushPending(account)
        loseAnswerOf("PUT")
        repository.resolveConflict(account, note.id, NoteConflictResolution.KEEP_LOCAL)

        repository.resolveConflict(account, note.id, NoteConflictResolution.KEEP_BOTH)
        sync()

        assertEquals(listOf("mine"), texts())
    }

    @Test
    fun `going on writing after an answer is lost is not a conflict with ourselves`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "v2", ""))
        loseAnswerOf("PUT")
        sync.pushPending(account)
        edit(note.id, NoteDraft("n", "v2", ""), NoteDraft("n", "v3", ""))

        sync()

        assertEquals(emptyList(), repository.observeConflicts(account).first())
        assertEquals(listOf("v3"), texts())
    }

    @Test
    fun `nor if the network fails while it was being tried again`() = runTest {
        val note = server.add("n", "v1")
        sync()
        // The text is saved, the rest of the PUT finds the file locked, and the next attempt no longer gets there.
        server.halfway = {
            server.halfway = {}
            server.before = { server.before = {}; throw RuntimeException("Failed to connect") }
            throw HttpException(423, "Locked")
        }
        repository.updateNote(account, note.id, content = "v2")
        edit(note.id, NoteDraft("n", "v2", ""), NoteDraft("n", "v3", ""))

        sync()

        assertEquals(emptyList(), repository.observeConflicts(account).first())
        assertEquals(listOf("v3"), texts())
    }

    @Test
    fun `but what somebody else wrote after it still is`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "v2", ""))
        loseAnswerOf("PUT")
        sync.pushPending(account)
        server.change(note.id) { it.copy(content = "theirs") }
        edit(note.id, NoteDraft("n", "v2", ""), NoteDraft("n", "v3", ""))

        sync()

        assertEquals("theirs", repository.observeConflicts(account).first().single().remoteContent)
        assertEquals(listOf("theirs"), texts())
    }

    @Test
    fun `a title changed after an answer was lost is not forgotten if somebody stars the note`() = runTest {
        val id = write("n", "text")
        loseAnswerOf("POST")
        sync.pushPending(account)
        edit(id, NoteDraft("n", "text", ""), NoteDraft("other", "text", ""))
        whenDone("GET list") { server.change(server.all().single().id) { it.copy(favorite = true) } }

        sync()

        val note = server.all().single()
        assertEquals("other" to true, note.title to note.favorite)
    }

    @Test
    fun `a star that somebody sets while a text waits here is not a conflict`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "v2", ""))
        server.change(note.id) { it.copy(favorite = true) }

        sync.pushPending(account)

        assertEquals(emptyList(), repository.observeConflicts(account).first())
        assertEquals("v2" to true, server.all().single().let { it.content to it.favorite })
        assertTrue(dao.stored.single().favorite)
    }

    @Test
    fun `an error of the server is not the text of the note`() = runTest {
        val note = server.add("n", "text")
        sync()
        server.unreadable = note.id
        server.change(note.id) { it.copy(favorite = true) }

        sync()

        val row = dao.stored.single()
        assertEquals("text", row.content)
        assertFalse(row.readonly)
        sync()
        assertTrue(dao.stored.single().favorite, "the next list brings it")
    }

    @Test
    fun `a note that cannot be read for a moment is not taken for a read-only one`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "mine", ""))
        server.change(note.id) { it.copy(content = "theirs") }
        server.unreadable = note.id

        sync.pushPending(account)

        assertEquals("mine" to NotesSyncStatus.PENDING_UPDATE, dao.stored.single().let { it.content to it.syncStatus })
        sync.pushPending(account)
        assertEquals("theirs", repository.observeConflicts(account).first().single().remoteContent)
    }

    @Test
    fun `what is shared to a note that is being written is not lost`() = runTest {
        val note = server.add("n", "v1")
        sync()
        val opened = NoteDraft("n", "v1", "")
        server.before = { throw RuntimeException("Failed to connect") }
        repository.updateNote(account, note.id, content = "v1 shared")
        edit(note.id, opened, NoteDraft("n", "v1 typed", ""))
        server.before = {}

        sync()

        assertEquals(setOf("v1 typed", "v1 shared"), texts().toSet())
    }

    @Test
    fun `what is shared while the server refuses an earlier text is not lost`() = runTest {
        val note = server.add("n", "v1")
        sync()
        server.change(note.id) { it.copy(readonly = true) }
        whenDone("GET ${note.id}") { edit(note.id, NoteDraft("n", "v1 a", ""), NoteDraft("n", "v1 a b", "")) }

        repository.updateNote(account, note.id, content = "v1 a")
        sync()

        assertEquals(setOf("v1", "v1 a b"), texts().toSet())
    }

    @Test
    fun `what is written while a star finds out that the note is gone is not lost`() = runTest {
        val note = server.add("n", "v1")
        sync()
        repository.changeLocally(account, note.id, favorite = true)
        server.remove(note.id)
        server.before = {
            server.before = {}
            edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "v2", ""))
        }

        sync()
        sync()

        assertEquals(listOf("v2"), texts())
    }

    @Test
    fun `what is typed while a conflict is being resolved is not lost`() = runTest {
        for (resolution in listOf(NoteConflictResolution.KEEP_BOTH, NoteConflictResolution.KEEP_REMOTE)) {
            val note = server.add("n", "v1")
            sync()
            edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "mine", ""))
            server.change(note.id) { it.copy(content = "theirs") }
            sync.pushPending(account)
            whenDone("GET ${note.id}") {
                edit(note.id, NoteDraft("n", "mine", ""), NoteDraft("n", "mine and $resolution", ""))
            }

            repository.resolveConflict(account, note.id, resolution)

            assertEquals(1, dao.stored.count { it.content == "mine and $resolution" }, "$resolution")
        }
    }

    @Test
    fun `going on writing while mine goes up is not the same conflict again`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "mine", ""))
        server.change(note.id) { it.copy(content = "theirs") }
        sync.pushPending(account)
        whenDone("PUT") { edit(note.id, NoteDraft("n", "mine", ""), NoteDraft("n", "mine and more", "")) }

        repository.resolveConflict(account, note.id, NoteConflictResolution.KEEP_LOCAL)
        sync()

        assertEquals(emptyList(), repository.observeConflicts(account).first())
        assertEquals(listOf("mine and more"), texts())
    }

    @Test
    fun `keeping mine does not replace a text that has not been shown`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "mine", ""))
        server.change(note.id) { it.copy(content = "theirs") }
        sync.pushPending(account)
        server.change(note.id) { it.copy(content = "theirs, and more") }

        val result = repository.resolveConflict(account, note.id, NoteConflictResolution.KEEP_LOCAL)

        assertTrue(result.isFailure, "the user has to look at it again")
        assertEquals(listOf("theirs, and more"), texts())
        assertEquals("theirs, and more", repository.observeConflicts(account).first().single().remoteContent)
        repository.resolveConflict(account, note.id, NoteConflictResolution.KEEP_LOCAL).getOrThrow()
        assertEquals(listOf("mine"), texts())
    }

    @Test
    fun `a star taken away on the web after setting it here is taken away here`() = runTest {
        val note = server.add("n", "text")
        sync()
        repository.changeLocally(account, note.id, favorite = true)
        sync.pushPending(account)
        // The server is back to what the list was the last time that it was asked for.
        server.change(note.id) { it.copy(favorite = false) }

        repository.getNotes(account)

        assertFalse(dao.stored.single().favorite)
    }

    @Test
    fun `and also if the star was seen when opening the note`() = runTest {
        val note = server.add("n", "text")
        sync()
        server.change(note.id) { it.copy(favorite = true) }
        repository.getNote(account, note.id)
        server.change(note.id) { it.copy(favorite = false) }

        repository.getNotes(account)

        assertFalse(dao.stored.single().favorite)
    }

    @Test
    fun `an empty note moved to a category before finding it is not created twice`() = runTest {
        val id = write("n", "")
        loseAnswerOf("POST")
        sync.pushPending(account)
        repository.changeLocally(account, id, category = "work")

        sync()

        assertEquals(listOf("n" to "work"), server.all().map { it.title to it.category })
    }

    @Test
    fun `a new note that turns out not to be deletable does not stay hidden in the queue`() = runTest {
        val id = write("n", "text")
        loseAnswerOf("POST")
        sync.pushPending(account)
        repository.deleteNote(account, id)
        server.change(server.all().single().id) { it.copy(readonly = true) }

        sync()

        assertEquals(server.all().map { it.id }, repository.observeNotes(account).first().map { it.id })
        assertEquals(listOf("n"), sync.refusedChanges.value.map { it.title })
    }

    @Test
    fun `the note takes the title that the server gives it`() = runTest {
        val note = server.add("n", "text")
        sync()
        edit(note.id, NoteDraft("n", "text", ""), NoteDraft("a/b: c?", "text", ""))

        sync.pushPending(account)

        assertEquals("ab c", dao.stored.single().title)
    }

    /** The version before these columns were used while an edit waits left there what the user had to compare. */
    @Test
    fun `an edit that comes from a conflict of an earlier version asks again`() = runTest {
        val note = server.add("n", "v1")
        sync()
        server.change(note.id) { it.copy(content = "theirs") }
        val theirs = server.all().single()
        dao.upsertNote(
            dao.stored.single().copy(
                content = "mine", syncStatus = NotesSyncStatus.PENDING_UPDATE,
                localModified = 1, pendingFields = "content",
                conflictRemoteContent = theirs.content, conflictRemoteEtag = theirs.etag
            )
        )

        sync()

        assertEquals(listOf("theirs"), texts())
        assertEquals("theirs", repository.observeConflicts(account).first().single().remoteContent)
    }

    @Test
    fun `and so does a note in conflict that could not be deleted`() = runTest {
        val note = server.add("n", "v1")
        sync()
        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "mine", ""))
        server.change(note.id) { it.copy(content = "theirs") }
        sync.pushPending(account)
        server.before = { if (it.startsWith("DELETE")) throw RuntimeException("Failed to connect") }
        repository.deleteNote(account, note.id)
        server.before = { if (it.startsWith("DELETE")) throw HttpException(403, "Forbidden") }

        repeat(3) { sync() }

        assertEquals(listOf("theirs"), texts())
        assertEquals(1, repository.observeConflicts(account).first().size)
    }

    @Test
    fun `a note created again that turns out to be the restored one is followed to it`() = runTest {
        val note = server.add("n", "v1")
        sync()
        val id = edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("other", "v1", "")).id
        server.remove(note.id)
        server.before = { if (it.startsWith("POST")) { server.before = {}; throw HttpException(504, "Timeout") } }
        sync.pushPending(account)
        val temporary = UploadedIds.of(UploadedIds.NOTES, id)!!
        server.restore(note.copy(title = "other"))

        sync()

        assertEquals(listOf(note.id), dao.stored.map { it.id })
        assertNull(UploadedIds.of(UploadedIds.NOTES, note.id), "it would go round in circles")
        assertEquals(note.id, repository.uploadedNoteId(temporary))
    }

    @Test
    fun `resolving a conflict does not forget the rest of what was changed here`() = runTest {
        for (resolution in listOf(NoteConflictResolution.KEEP_LOCAL, NoteConflictResolution.KEEP_BOTH)) {
            val note = server.add("n $resolution", "v1")
            sync()
            edit(note.id, NoteDraft("n $resolution", "v1", ""), NoteDraft("mine $resolution", "same", "work"))
            server.change(note.id) { it.copy(content = "theirs") }
            sync.pushPending(account)
            // Somebody writes the same in the meantime.
            server.change(note.id) { it.copy(content = "same") }

            repository.resolveConflict(account, note.id, resolution).getOrThrow()
            sync()

            val there = server.all().single { it.id == note.id }
            assertEquals("mine $resolution" to "work", there.title to there.category)
        }
        assertEquals(2, server.all().size)
    }

    @Test
    fun `a note that can never be read does not make the list come whole every time`() = runTest {
        server.broken += server.add("broken", "?").id
        server.add("n", "text")
        sync()
        val etag = server.lastNotesEtag
        server.lastNotesEtag = null

        sync()

        assertNull(server.lastNotesEtag, "it was a 304, after $etag")
    }

    @Test
    fun `nor stops for ever a new note that could be it`() = runTest {
        server.broken += server.add("broken", "?").id
        for (title in listOf("", "broken")) {
            write(title, "text of '$title'")
            server.before = { if (it.startsWith("POST")) { server.before = {}; throw HttpException(504, "Timeout") } }
            sync.pushPending(account)
        }

        repeat(2) { sync() }

        assertTrue(dao.stored.all { it.syncStatus == NotesSyncStatus.SYNCED })
        assertEquals(setOf("?", "text of ''", "text of 'broken'"), texts().toSet())
        assertEquals(3, texts().size)
    }

    @Test
    fun `but the first time it waits - because it may be it`() = runTest {
        write("n", "text")
        loseAnswerOf("POST")
        sync.pushPending(account)
        server.unreadable = server.all().single().id

        repeat(2) { sync() }

        assertEquals(listOf("text"), texts())
    }

    @Test
    fun `signing out while a new note goes up does not delete it`() = runTest {
        write("n", "text")
        whenDone("POST") { repository.clearLocalCache() }
        sync.pushPending(account)

        sync()

        assertEquals(listOf("text"), texts())
        assertEquals(listOf("text"), repository.observeNotes(account).first().map { it.content })
    }

    @Test
    fun `what is written just when a new note gets its id is written in it`() = runTest {
        val id = write("n", "v1")
        dao.afterRead = { sync.pushPending(account) }
        edit(id, NoteDraft("n", "v1", ""), NoteDraft("n", "v2", ""))

        sync()

        assertEquals(listOf("v2"), texts())
        assertEquals(server.all().map { it.id }, dao.stored.map { it.id })
    }

    @Test
    fun `a text that arrives just when the editor saves is a conflict too`() = runTest {
        val note = server.add("n", "v1")
        sync()
        server.change(note.id) { it.copy(content = "theirs") }
        dao.afterRead = { repository.getNotes(account) }

        edit(note.id, NoteDraft("n", "v1", ""), NoteDraft("n", "mine", ""))
        sync()

        assertEquals(listOf("theirs"), texts())
        assertEquals("mine", repository.observeConflicts(account).first().single().note.content)
    }

    @Test
    fun `what cannot be saved because the note has just become read-only is not taken for saved`() = runTest {
        val note = server.add("n", "v1")
        sync()
        server.change(note.id) { it.copy(readonly = true) }
        dao.afterRead = { repository.getNote(account, note.id) }

        val saved = repository.saveDraft(account, note.id, NoteDraft("n", "v2", ""), NoteDraft("n", "v1", ""))

        assertTrue(saved.isFailure, "the editor keeps the text only if it knows")
    }

    @Test
    fun `a new note deleted just when it was going up does not go up`() = runTest {
        val id = write("n", "text")
        dao.afterRead = { repository.deleteNote(account, id) }

        sync()

        assertEquals(emptyList(), texts())
        assertTrue(dao.stored.isEmpty())
    }

    @Test
    fun `and with the title changed just then it goes up with the new one`() = runTest {
        val id = write("n", "text")
        dao.afterRead = { edit(id, NoteDraft("n", "text", ""), NoteDraft("other", "text", "")) }

        repeat(2) { sync() }

        assertEquals(listOf("other"), server.all().map { it.title })
    }

    @Test
    fun `and what is deleted just then stays deleted`() = runTest {
        val id = write("n", "v1")
        loseAnswerOf("POST")
        sync.pushPending(account)
        dao.afterRead = { sync.pushPending(account) }
        repository.deleteNote(account, id)

        sync()

        assertEquals(emptyList(), texts())
        assertTrue(dao.stored.isEmpty())
    }

    @Test
    fun `deleting a note restored on the server does not delete the one that took its place`() = runTest {
        val old = server.add("n", "v1")
        sync()
        edit(old.id, NoteDraft("n", "v1", ""), NoteDraft("n", "v2", ""))
        server.remove(old.id)
        sync()
        server.restore(old)
        sync()

        repository.deleteNote(account, old.id)

        assertEquals(listOf("v2"), texts())
    }

    private companion object {
        var firstId = 5_000_000
    }
}
