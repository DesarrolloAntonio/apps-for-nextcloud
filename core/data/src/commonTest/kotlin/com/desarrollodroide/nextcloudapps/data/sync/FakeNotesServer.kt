package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO

/**
 * The Notes app of the server, as its code and its answers say it is:
 *
 * - The title is a file name: some characters are dropped, an empty one is "New note", and the second note with the
 *   same title in a category is "Title (2)".
 * - The ETag is a hash of the note, so it goes back to an earlier value when the note does. Neither a star nor a
 *   category change the modification date.
 * - The PUT writes the fields one after another, so it can fail halfway.
 * - The list says that a note can be written even if it cannot, and a note whose file cannot be read comes with an
 *   error as its text.
 *
 * @param lastId the ids go on from there: the app remembers in memory which one each note was given.
 */
internal class FakeNotesServer(private var lastId: Int = 0) : NotesApi {

    data class Stored(
        val id: Int,
        val title: String,
        val category: String,
        val content: String,
        val favorite: Boolean = false,
        val modified: Long = 0,
        val readonly: Boolean = false,
        val lastUpdate: Long = 0
    ) {
        val etag get() = "${copy(lastUpdate = 0).hashCode()}"
    }

    private val notes = mutableMapOf<Int, Stored>()
    var now = 1_800_000_000L

    override var lastNotesEtag: String? = null

    /** What happens when a request arrives and once it is done, before its answer. They can fail. */
    var before: suspend (request: String) -> Unit = {}
    var afterwards: suspend (request: String) -> Unit = {}

    /** Between two fields of a PUT. */
    var halfway: () -> Unit = {}

    /** The next time that the file of this note is read, it cannot be. */
    var unreadable: Int? = null

    /** The files of these notes can never be read. */
    val broken = mutableSetOf<Int>()

    /** What the device does to a text: the server cannot know whether it has been seen there. */
    var onReplacedByDevice: (note: Stored, content: String) -> Unit = { _, _ -> }
    var onDeletedByDevice: (note: Stored) -> Unit = {}
    var onDeleteRefused: (note: Stored) -> Unit = {}

    fun all(): List<Stored> = notes.values.sortedWith(compareBy({ it.lastUpdate }, { it.id }))

    // ── What others do ──

    fun add(title: String, content: String, category: String = ""): Stored {
        val id = ++lastId
        return store(Stored(id, freeTitle(title, category, id), folder(category), content, modified = now))
    }

    fun change(id: Int, change: (Stored) -> Stored) {
        val old = notes.getValue(id)
        val new = change(old)
        val category = folder(new.category)
        val sameName = new.title == old.title && category == old.category
        store(
            new.copy(
                title = if (sameName) old.title else freeTitle(new.title, category, id),
                category = category,
                modified = if (new.content != old.content) now else old.modified
            )
        )
    }

    fun remove(id: Int) {
        notes.remove(id)
    }

    /** Out of the trash: it has the id it had. */
    fun restore(note: Stored) {
        store(note.copy(title = freeTitle(note.title, note.category, note.id)))
    }

    // ── What the device asks for ──

    override suspend fun getNotes(
        category: String?,
        exclude: String,
        pruneBefore: Long?,
        chunkSize: Int?,
        chunkCursor: String?,
        ifNoneMatch: String?
    ): List<NoteDTO> = answer("GET list") {
        val list = all().filter { category == null || it.category == category }
            .map { it.read().let { dto -> if (dto.error) dto else dto.copy(readonly = false) } }
        val etag = "list${list.hashCode()}"
        if (ifNoneMatch == etag) throw NotModifiedException("Not modified")
        lastNotesEtag = etag
        list
    }

    override suspend fun getNote(id: Int, exclude: String): NoteDTO = answer("GET $id") { find(id).read() }

    override suspend fun createNote(title: String, content: String, category: String, favorite: Boolean): NoteDTO =
        answer("POST '$title' '$content'") {
            val note = add(title, content, category)
            store(note.copy(favorite = favorite)).read()
        }

    override suspend fun updateNote(
        id: Int,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?,
        ifMatch: String?
    ): NoteDTO = answer("PUT $id title=$title content=$content category=$category favorite=$favorite") {
        val note = find(id)
        if (ifMatch != null && ifMatch != note.etag) throw HttpException(412, "Precondition Failed")
        if (content != null && content != note.content) {
            note.ensureWritable()
            onReplacedByDevice(note, content)
            change(id) { it.copy(content = content) }
        }
        halfway()
        if (title != null && title != note.title || category != null && category != note.category) {
            note.ensureWritable()
            change(id) { it.copy(title = title ?: it.title, category = category ?: it.category) }
        }
        if (favorite != null) change(id) { it.copy(favorite = favorite) }
        find(id).read()
    }

    override suspend fun deleteNote(id: Int): Unit = answer("DELETE $id") {
        // The client takes a 404 as done.
        val note = notes[id] ?: return@answer
        if (note.readonly) onDeleteRefused(note)
        note.ensureWritable()
        onDeletedByDevice(note)
        notes.remove(id)
    }

    private suspend fun <T> answer(request: String, block: () -> T): T {
        before(request)
        val answer = block()
        afterwards(request)
        return answer
    }

    private fun find(id: Int) = notes[id] ?: throw HttpException(404, "Not Found")

    private fun Stored.ensureWritable() {
        if (readonly) throw HttpException(403, "Forbidden")
    }

    private fun store(note: Stored): Stored {
        val changed = notes[note.id]?.etag != note.etag
        return note.copy(lastUpdate = if (changed) now else note.lastUpdate).also { notes[note.id] = it }
    }

    private fun Stored.read(): NoteDTO {
        val dto = NoteDTO(id, title, content, category, favorite, modified, readonly, etag)
        if (unreadable != id && id !in broken) return dto
        unreadable = null
        return dto.copy(
            content = READ_ERROR, readonly = true, etag = "$etag?", error = true, errorType = "LockedException"
        )
    }

    private fun folder(category: String) =
        category.split("/").map { it.trim() }.filter { it.isNotEmpty() }.joinToString("/")

    private fun freeTitle(title: String, category: String, id: Int): String {
        val safe = title.filterNot { it in "*|/\\:\"<>?" }.trimStart('.', ' ').trim().lineSequence().first()
            .ifEmpty { "New note" }
        val taken = notes.values.any { it.id != id && it.title == safe && it.category == folder(category) }
        if (!taken) return safe
        val (name, number) = NUMBERED.matchEntire(safe)?.destructured ?: return freeTitle("$safe (2)", category, id)
        return freeTitle("$name (${number.toInt() + 1})", category, id)
    }

    companion object {
        const val READ_ERROR = "Error: OCP\\Lock\\LockedException"
        private val NUMBERED = Regex("""(.*) \((\d+)\)""")
    }
}
