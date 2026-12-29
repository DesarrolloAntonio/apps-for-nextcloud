package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNoteDao
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepositoryImpl
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/**
 * The device and the server change the same notes at random while the network fails and the app dies. In the end both
 * have to say the same, with no note twice and with everything that somebody wrote and nobody replaced or deleted.
 *
 * Every text is made of words that are only written once, so it is known where each one has to be.
 */
class NotesChaosTest {

    @BeforeTest
    fun quiet() = Logger.setMinSeverity(Severity.Assert)

    @AfterTest
    fun talkAgain() = Logger.setMinSeverity(Severity.Verbose)

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")
    private val accountId = "ana@https://c"

    /** The system kills the app: nothing in it gets to know, so it is not an `Exception`. */
    private class AppKilled : Throwable("killed")

    private inner class World(seed: Int) {
        val random = Random(seed)
        val server = FakeNotesServer(lastId = (seed + 1) * 1000)
        val dao = FakeNoteDao()
        val guard = SignOutGuard()
        var repository = NotesRepositoryImpl(server, dao, guard)
        var sync = NotesSyncManager(server, dao, guard)
        val log = mutableListOf<String>()

        /** The words that have to be somewhere in the end: nobody has replaced or deleted them after seeing them. */
        val alive = mutableSetOf<String>()

        /** The ones that can be there or not: somebody else changed the note before the device knew that it was up. */
        val either = mutableSetOf<String>()

        /** Replaced since then, but a conflict had already put them in a note of their own. */
        val old = mutableSetOf<String>()

        /** The trash of the server. */
        val trash = mutableListOf<FakeNotesServer.Stored>()

        /** Texts of the notes that were deleted here. */
        val deletedHere = mutableSetOf<String>()

        /** The editor: what it had when it was opened. */
        var editor: Pair<Int, NoteDraft>? = null
        var words = 0
        var insideRequest = false

        init {
            server.onReplacedByDevice = { note, content ->
                // What is kept in another note here is not lost.
                val lost = note.content.words() - content.words() - dao.stored.flatMap { it.content.words() }.toSet()
                assertTrue(lost.none { it in alive }, "Replaced on the server without having been seen: $lost in $note")
            }
            server.onDeletedByDevice = { note ->
                val hidden = row(note.id)?.syncStatus == NotesSyncStatus.PENDING_DELETE
                assertTrue(hidden || note.content in deletedHere, "Deleted, and nobody did: $note")
                alive -= note.allWords()
                trash += note
            }
            // The text written in a note that cannot be deleted either goes on waiting.
            server.onDeleteRefused = { note -> deleteRefused(row(note.id)) }
        }

        fun String.words() = split(" ").filter { WORD.matches(it) }.toSet()
        fun FakeNotesServer.Stored.allWords() = (title + " " + content).words()
        fun word() = "w${++words}".also { alive += it }

        suspend fun visible(): List<Note> = repository.observeNotes(account).first()
        fun row(id: Int): NoteEntity? = dao.stored.firstOrNull { it.id == id }

        suspend fun step() {
            server.now += random.nextLong(3)
            when (random.nextInt(100)) {
                in 0..37 -> userAction()
                in 38..57 -> somebodyElse()
                in 58..75 -> trouble()
                in 76..79 -> answerOne(NoteConflictResolution.entries.random(random))
                in 80..89 -> request("push") { sync.pushPending(account) }
                else -> request("sync") {
                    sync.pushPending(account)
                    repository.getNotes(account)
                }
            }
        }

        /** Something that talks to the server, and that the death of the app interrupts. */
        suspend fun request(what: String, block: suspend () -> Unit) {
            log += what
            try {
                block()
            } catch (e: AppKilled) {
                log += "  the app dies"
                repository = NotesRepositoryImpl(server, dao, guard)
                sync = NotesSyncManager(server, dao, guard)
                editor = null
            }
        }

        suspend fun userAction() {
            val note = visible().randomOrNull(random)
            when (random.nextInt(100)) {
                in 0..11 -> {
                    val draft = newDraft()
                    log += "here: new $draft"
                    repository.saveDraft(account, null, draft, opened = null).getOrThrow()
                }
                in 12..19 -> {
                    val draft = newDraft()
                    request("here: shared as a new note $draft") {
                        repository.createNote(account, draft.title, draft.content, draft.category, random.nextBoolean())
                    }
                }
                in 20..39 -> if (note != null) {
                    editor = note.id to NoteDraft(note.title, note.content, note.category)
                    save()
                }
                in 40..46 -> if (note != null) {
                    log += "here: opens ${note.id} '${note.content}'"
                    editor = note.id to NoteDraft(note.title, note.content, note.category)
                }
                in 47..61 -> save()
                in 62..68 -> if (note != null) {
                    val more = word()
                    request("here: $more shared to ${note.id}") {
                        val current = note.id.takeIf { it > 0 }
                            ?.let { repository.getNote(account, it).getOrNull() }
                            ?: visible().firstOrNull { it.id == note.id } ?: note
                        repository.updateNote(account, note.id, content = "${current.content} $more".trim())
                            .onFailure { alive -= more }
                    }
                    // The app died before keeping it anywhere, and nobody was told that it was saved.
                    if ((dao.stored.map { it.content } + server.all().map { it.content }).none { more in it.words() }) {
                        alive -= more
                    }
                }
                in 69..76 -> if (note != null) {
                    log += "here: star ${note.id} ${!note.favorite}"
                    repository.changeLocally(account, note.id, favorite = !note.favorite)
                }
                in 77..83 -> if (note != null) {
                    val category = CATEGORIES.random(random)
                    log += "here: ${note.id} to '$category'"
                    repository.changeLocally(account, note.id, category = category)
                }
                in 84..93 -> if (note != null) {
                    val row = row(note.id)
                    // Deleting the note that is open closes the editor.
                    if (editor?.first == note.id) editor = null
                    alive -= (note.title + " " + note.content).words()
                    // If its answer was lost and the title does not say for sure that it is ours, it is not deleted
                    // there.
                    if (note.id < 0) old += (note.title + " " + note.content + " " + row?.sentContent).words()
                    deletedHere.addAll(listOfNotNull(note.content, row?.sentContent))
                    request("here: ${note.id} deleted '${note.content}'") {
                        repository.deleteNote(account, note.id).onFailure { deleteRefused(row) }
                    }
                }
                else -> if (note != null && note.id > 0) {
                    request("here: looks at ${note.id}") { repository.getNote(account, note.id) }
                }
            }
        }

        private fun newDraft(): NoteDraft {
            val title = TITLES.random(random)
            val known = server.all().randomOrNull(random)?.content.orEmpty()
            if (title != null && known.isNotEmpty() && random.nextInt(8) == 0) {
                // The same text in two notes: which one is which can only be told by the title.
                either += known.words()
                return NoteDraft(title, known, CATEGORIES.random(random))
            }
            return if (title == null) NoteDraft(word(), "", CATEGORIES.random(random))
            else NoteDraft(title, word(), CATEGORIES.random(random))
        }

        /** Saves what the editor has: the note is rewritten, continued or renamed. */
        private suspend fun save() {
            val (id, opened) = editor ?: return
            // Without anything typed, the editor of a note that is gone is closed.
            val gone = row(id) == null && repository.uploadedNoteId(id) == null
            val draft = when (if (gone) 2 else random.nextInt(4)) {
                0 -> opened.copy(title = TITLES.filterNotNull().random(random))
                1 -> opened.copy(content = word())
                else -> opened.copy(content = "${opened.content} ${word()}".trim())
            }
            // With an empty note, the title is all there is to recognise it by if its answer was lost.
            if (row(id)?.let { it.id < 0 && it.postAttempted } == true) either += opened.title.words()
            log += "here: writes $id '${opened.content}' -> $draft"
            repository.saveDraft(account, id, draft, opened).onSuccess {
                alive -= (opened.title + " " + opened.content).words() - (draft.title + " " + draft.content).words()
                editor = it.id to draft
                if (server.all().none { note -> note.id == it.id }) createdAgain(it.id)
                // The note was gone, and what is saved is a new one.
                if (it.id != id && repository.uploadedNoteId(id) != it.id) {
                    alive += (it.title + " " + it.content).words()
                }
            }.onFailure {
                log += "  not saved"
                alive -= draft.content.words() - opened.content.words()
                editor = null
            }
        }

        /** What was written or renamed here in a note that somebody deletes brings the whole note back. */
        private fun createdAgain(id: Int) {
            row(id)?.takeIf { it.syncStatus != NotesSyncStatus.PENDING_DELETE }?.let { writtenIn(it) }
        }

        private fun deleteRefused(row: NoteEntity?) {
            if (row != null && "content" in row.pendingFields.orEmpty()) writtenIn(row)
        }

        private fun writtenIn(row: NoteEntity) {
            val pending = row.pendingFields.orEmpty()
            if ("title" !in pending && "content" !in pending) return
            // Halfway through a request it may have just gone up.
            (if (insideRequest) either else alive) += (row.title + " " + row.content).words()
        }

        private fun somebodyElse() {
            val note = server.all().randomOrNull(random)
            // The answer to that text was lost. If it is changed or deleted before the device finds it, there is
            // nothing left to recognise it by: a new note is created again, and an edit is a conflict.
            dao.stored.filter { it.sentContent != null && it.sentContent == note?.content }
                .forEach { either += (it.title + " " + it.content + " " + it.sentContent).words() }
            dao.stored.filter { it.id < 0 && it.content == note?.content }.forEach { old += it.content.words() }
            when (random.nextInt(100)) {
                in 0..11 -> {
                    val title = TITLES.filterNotNull().random(random)
                    log += "there: new ${server.add(title, word(), CATEGORIES.random(random))}"
                }
                in 12..39 -> if (note != null && !note.readonly) {
                    val keeps = random.nextBoolean()
                    if (!keeps) alive -= note.content.words()
                    val content = if (keeps) "${note.content} ${word()}".trim() else word()
                    log += "there: ${note.id} '${note.content}' -> '$content'"
                    server.change(note.id) { it.copy(content = content) }
                }
                in 40..59 -> if (note != null) {
                    log += "there: star ${note.id} ${!note.favorite}"
                    server.change(note.id) { it.copy(favorite = !it.favorite) }
                }
                in 60..69 -> if (note != null) {
                    val category = CATEGORIES.random(random)
                    log += "there: ${note.id} to '$category'"
                    server.change(note.id) { it.copy(category = category) }
                }
                in 70..72 -> trash.randomOrNull(random)?.let {
                    log += "there: ${it.id} restored '${it.content}'"
                    trash -= it
                    server.restore(it)
                    // It may be here again as another one.
                    either += it.allWords()
                }
                in 73..77 -> if (note != null && note.content.isNotEmpty()) {
                    alive -= note.title.words()
                    val title = TITLES.filterNotNull().random(random)
                    log += "there: ${note.id} renamed '$title'"
                    server.change(note.id) { it.copy(title = title) }
                }
                in 78..93 -> if (note != null) {
                    log += "there: ${note.id} deleted '${note.content}'"
                    alive -= note.allWords()
                    server.remove(note.id)
                    trash += note
                    createdAgain(note.id)
                }
                else -> if (note != null) {
                    log += "there: ${note.id} can only be read"
                    server.change(note.id) { it.copy(readonly = true) }
                }
            }
        }

        private fun trouble() {
            when (random.nextInt(100)) {
                in 0..34 -> once(afterwards = true, "the answer is lost") { throw lostAnswer() }
                in 35..49 -> once(afterwards = false, "no connection") { throw neverSent() }
                in 50..59 -> once(afterwards = false, "busy") {
                    throw HttpException(listOf(500, 503).random(random), "busy")
                }
                in 60..69 -> once(random.nextBoolean(), "the app dies") { throw AppKilled() }
                in 70..87 -> once(random.nextBoolean(), "meanwhile") {
                    if (random.nextInt(4) == 0) somebodyElse() else userAction()
                }
                in 88..93 -> {
                    log += "network: locked halfway through a PUT"
                    server.halfway = { server.halfway = {}; throw HttpException(423, "Locked") }
                }
                else -> server.all().randomOrNull(random)?.let {
                    log += "network: ${it.id} cannot be read"
                    server.unreadable = it.id
                }
            }
        }

        private fun once(afterwards: Boolean, what: String, block: suspend () -> Unit) {
            var left = random.nextInt(4)
            log += "network: $what after $left ${if (afterwards) "(done)" else ""}"
            val hook: suspend (String) -> Unit = hook@{ request ->
                if (insideRequest || left-- > 0) return@hook
                if (afterwards) server.afterwards = {} else server.before = {}
                log += "  $request: $what"
                insideRequest = true
                try {
                    block()
                } finally {
                    insideRequest = false
                }
            }
            if (afterwards) server.afterwards = hook else server.before = hook
        }

        private fun lostAnswer(): Exception = when (random.nextInt(5)) {
            0 -> RuntimeException("Connection reset")
            1 -> RuntimeException("Software caused connection abort")
            2 -> RuntimeException("Error Domain=NSURLErrorDomain Code=-1005")
            3 -> RuntimeException("Request timeout has expired")
            else -> HttpException(504, "Gateway Timeout")
        }

        private fun neverSent(): Exception = when (random.nextInt(3)) {
            0 -> RuntimeException("Failed to connect to /10.0.0.1:443")
            1 -> RuntimeException("No address associated with hostname")
            else -> RuntimeException("Error Domain=NSURLErrorDomain Code=-1009")
        }

        suspend fun answerOne(resolution: NoteConflictResolution): Boolean {
            val conflict = repository.observeConflicts(account).first().randomOrNull(random) ?: return false
            val (mine, theirs) = conflict.note.content.words() to conflict.remoteContent.words()
            val before = alive.toSet()
            request("here: conflict ${conflict.note.id} mine=$mine theirs=$theirs -> $resolution") {
                when (resolution) {
                    NoteConflictResolution.KEEP_LOCAL -> alive -= theirs - mine
                    NoteConflictResolution.KEEP_REMOTE -> alive -= mine - server.all().flatMap { it.allWords() }.toSet()
                    NoteConflictResolution.KEEP_BOTH -> {
                        old += mine
                        // Somebody deleted theirs after the conflict.
                        if (server.all().none { it.id == conflict.note.id }) either += theirs - mine
                    }
                }
                repository.resolveConflict(account, conflict.note.id, resolution)
            }
            if (row(conflict.note.id)?.syncStatus == NotesSyncStatus.CONFLICT) {
                // Not answered yet: nothing has been given up, except what may have been replaced already.
                val left = (dao.stored.map { it.content } + server.all().map { it.content }).flatMap { it.words() }
                alive += before.filter { it in left }
                old += mine
            }
            return true
        }

        suspend fun settle() {
            log += "── the network works ──"
            server.before = {}
            server.afterwards = {}
            server.halfway = {}
            server.unreadable = null
            repeat(6) {
                server.now += 5
                sync.pushPending(account).getOrThrow()
                repository.getNotes(account).getOrThrow()
                while (answerOne(NoteConflictResolution.KEEP_BOTH)) Unit
            }
        }

        fun check() {
            val left = dao.stored.filter { it.syncStatus != NotesSyncStatus.SYNCED }
            assertTrue(left.isEmpty(), "Not settled: ${left.map { it.id to it.syncStatus }}")
            val there = server.all().sortedBy { it.id }
            assertEquals(
                there.map { listOf(it.id, it.title, it.category, it.content, it.favorite) },
                dao.stored.sortedBy { it.id }.map { listOf(it.id, it.title, it.category, it.content, it.favorite) },
                "Not the same"
            )
            val wrong = dao.stored.filter { row -> row.readonly && there.none { it.id == row.id && it.readonly } }
            assertTrue(wrong.isEmpty(), "They can be written: $wrong")
            val twice = there.groupBy { it.content.ifEmpty { it.title.substringBefore(" (") } }
                .filter { (text, notes) -> notes.size > 1 && text.words().any { it !in either } }
            assertTrue(twice.isEmpty(), "Twice: ${twice.values}")
            val lost = (alive - either).filter { word -> there.none { word in it.allWords() } }
            assertTrue(lost.isEmpty(), "Lost: $lost")
            val back = there.filter { note ->
                val words = note.allWords()
                !note.readonly && words.isNotEmpty() && words.none { it in alive || it in either || it in old }
            }
            assertTrue(back.isEmpty(), "Replaced or deleted, and it is back: $back")
        }
    }

    @Test
    fun `whatever happens both sides end up the same and nothing written is lost`() = runTest(timeout = 10.minutes) {
        val failures = mutableMapOf<String, MutableList<Pair<Int, String>>>()
        repeat(ROUNDS) { seed ->
            val world = World(seed)
            with(world) {
                try {
                    repeat(2) { server.add("note $it", word(), "") }
                    repository.getNotes(account)
                    repeat(STEPS) { step() }
                    settle()
                    check()
                } catch (e: Throwable) {
                    val kind = e.message.orEmpty().substringBefore(":").take(60)
                    failures.getOrPut(kind) { mutableListOf() } += seed to "${e.message}\n${log.joinToString("\n")}"
                }
            }
        }
        assertTrue(
            failures.isEmpty(),
            failures.entries.joinToString("\n\n") { (kind, seeds) ->
                val (seed, story) = seeds.minBy { it.second.length }
                "$kind: ${seeds.size} of $ROUNDS. The shortest, seed $seed:\n$story"
            }
        )
    }

    private companion object {
        /** On iOS the test has a minute, and there it is much slower. */
        const val ROUNDS = 400
        const val STEPS = 14
        val WORD = Regex("w\\d+")

        /** The ones the server changes, one that is always taken, and none: then the word is the title. */
        val TITLES = listOf("same", "", "a/b: c?", null)
        val CATEGORIES = listOf("", "work", "work/ home /")
    }
}
