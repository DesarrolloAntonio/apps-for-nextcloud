package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.CreateBookmarkRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.CreateFolderRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderHashResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.RenameTagRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.TagResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.UpdateBookmarkRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.UpdateFolderRequestDTO

/** The connection was cut: nobody knows whether the server did what it was asked for. */
class NoAnswer : Exception("no answer")

/** As Android calls it: the request has not even gone out. */
private class UnknownHostException : Exception("no network")

private const val ME = "alice"

private const val ROOT = -1
private const val MAX_CALLS = 1_000

/**
 * The server of one user, with what the real one has been seen to do: one bookmark per address, also counting the ones
 * in the trash; the trash by folder; and "success" for things that delete a bookmark for good.
 */
class FakeBookmarksServer(base: BookmarksApi = FakeBookmarksApi()) : BookmarksApi by base {

    /** @property places the folders it is in; `false`, in the trash: it was taken out, or the folder was deleted. */
    data class Mark(
        val id: Int,
        val url: String,
        val title: String,
        val description: String,
        val tags: Set<String>,
        val places: Map<Int, Boolean>,
        val added: Long,
        val modified: Long,
        val owner: String = ME
    )

    data class Folder(
        val id: Int,
        val title: String,
        val parent: Int,
        val isTrashed: Boolean = false,
        val owner: String = ME
    )

    val marks = mutableMapOf<Int, Mark>()
    val folders = mutableMapOf<Int, Folder>()

    /** The ones that nobody can get back. */
    val erased = mutableListOf<Mark>()

    /** The one that the last request to create has made or changed. */
    var lastPosted = 0
        private set

    /** Called when the server is asked to delete a folder, with everything that hangs from it. */
    var deleting: (block: () -> Unit) -> Unit = { it() }

    /** The requests since somebody set it to 0: a sync that never ends would only look like a slow test. */
    var asked = 0

    var isOffline = false
    var isIos = false

    /** The clock of the server, in seconds. */
    var now: () -> Long = ::secondsNow
    val calls = mutableListOf<String>()
    private val before = mutableMapOf<String, suspend () -> Unit>()
    private val after = mutableMapOf<String, suspend () -> Unit>()
    private var nextId = 1_000

    /** What happens just before the server does the next [call], or before it answers. */
    fun beforeNext(call: String, what: suspend () -> Unit) { before[call] = what }
    fun afterNext(call: String, what: suspend () -> Unit) { after[call] = what }

    /** The same before any answer. */
    var afterwards: suspend () -> Unit = {}

    fun calm() {
        isOffline = false
        before.clear()
        after.clear()
    }

    private suspend fun <T> answer(call: String, block: () -> T): T {
        // iOS says the same when there is no network and when it is lost halfway.
        if (isOffline) throw if (isIos) NoAnswer() else UnknownHostException()
        calls += call
        asked++
        check(asked < MAX_CALLS) { "$asked requests in a row: it never ends" }
        before.remove(call)?.invoke()
        val result = block()
        after.remove(call)?.invoke()
        afterwards()
        return result
    }

    // ==================== What there is ====================

    /** Whether it hangs from the root through folders that are not in the trash. */
    fun isLive(folderId: Int): Boolean {
        var current = folderId
        val seen = mutableSetOf<Int>()
        while (current != ROOT) {
            val folder = folders[current] ?: return false
            if (folder.isTrashed || !seen.add(current)) return false
            current = folder.parent
        }
        return true
    }

    fun isInside(folderId: Int, ancestor: Int): Boolean =
        generateSequence(folders[folderId]) { folders[it.parent] }.take(folders.size + 1).any { it.id == ancestor }

    /** As the server tells it: also a folder that is in the trash, if it has been put there afterwards. */
    fun placesOf(mark: Mark): Set<Int> = mark.places.filterValues { it }.keys
    fun isLive(mark: Mark): Boolean = placesOf(mark).any { isLive(it) }
    fun liveMarks(): List<Mark> = marks.values.filter { isLive(it) }
    fun liveFolders(): List<Folder> = folders.values.filter { isLive(it.id) }
    fun tags(): Set<String> = liveMarks().flatMap { it.tags }.toSet()

    fun change(id: Int, block: (Mark) -> Mark) {
        marks[id] = block(marks.getValue(id)).copy(modified = now())
    }

    fun add(
        url: String,
        title: String,
        description: String = "",
        tags: Set<String> = emptySet(),
        folder: Int = ROOT,
        owner: String = ME
    ): Int {
        val id = nextId++
        marks[id] = Mark(id, normal(url), title, description, tags, mapOf(folder to true), now(), now(), owner)
        return id
    }

    /** It does not keep an address as it is written: with the name of the site in lower case, and a bar behind it. */
    fun normal(url: String): String {
        val site = url.substringAfter("://").substringBefore("/")
        val name = site.lowercase()
        return url.replace("://$site", "://$name").let { if (it.endsWith(name)) "$it/" else it }
    }

    /** With everything inside. What is put there later is not in the trash, but no list brings it. */
    fun trashFolder(id: Int) {
        val gone = folders.keys.filter { isInside(it, id) }.toSet()
        gone.forEach { folders[it] = folders.getValue(it).copy(isTrashed = true) }
        marks.values.toList().forEach { mark ->
            val places = mark.places.mapValues { (folder, isThere) -> isThere && folder !in gone }
            marks[mark.id] = mark.copy(places = places)
        }
    }

    fun addFolder(title: String, parent: Int = ROOT, owner: String = ME): Int =
        nextId++.also { folders[it] = Folder(it, title, parent, owner = owner) }

    fun moveToTrash(id: Int) = change(id) { mark -> mark.copy(places = mark.places.mapValues { false }) }

    private fun Mark.toDTO() = BookmarkDTO(
        id = id, url = url, title = title, description = description, added = added, lastmodified = modified,
        userId = owner, tags = tags.toList(), folders = placesOf(this).toList()
    )

    private fun ok(mark: Mark?) = BookmarkResponseDTO(status = "success", item = mark?.toDTO())
    private fun byUrl(url: String) = marks.values.firstOrNull { it.url == normal(url) && it.owner == ME }

    // ==================== Bookmarks ====================

    override suspend fun getBookmarks(
        tags: List<String>, folder: Int, url: String?, page: Int, limit: Int, sortBy: String, search: List<String>,
        conjunction: String, unavailable: Boolean?, archived: Boolean?, untagged: Boolean?, duplicated: Boolean?,
        rootOnly: Boolean
    ): BookmarkResponseDTO = answer("list") {
        val all = liveMarks()
            .filter { url == null || it.url == normal(url) }
            .filter { folder == ROOT || folder in placesOf(it) }
            .sortedWith(compareByDescending<Mark> { if (sortBy == "added") it.added else it.modified }.thenBy { it.id })
        BookmarkResponseDTO(status = "success", data = all.drop(page * limit).take(limit).map { it.toDTO() })
    }

    override suspend fun getBookmark(id: Int): BookmarkResponseDTO = answer("bookmark") {
        ok(marks[id] ?: throw HttpException(404, "Not found"))
    }

    /** An address that is already here, even in the trash, is changed instead of repeated. What is not sent stays. */
    override suspend fun createBookmark(request: CreateBookmarkRequestDTO): BookmarkResponseDTO = answer("create") {
        val targets = request.folders.ifEmpty { listOf(ROOT) }
        if (targets.any { it != ROOT && it !in folders }) throw HttpException(400, "Could not add bookmark")
        val id = byUrl(request.url)?.id
            ?: add(request.url, title = request.title ?: "page of ${request.url}").also { new ->
                change(new) { it.copy(places = emptyMap()) }
            }
        change(id) { mark ->
            mark.copy(
                title = request.title ?: mark.title,
                description = request.description ?: mark.description,
                tags = mark.tags + request.tags,
                places = mark.places + targets.associateWith { true }
            )
        }
        lastPosted = id
        ok(marks[id])
    }

    override suspend fun updateBookmark(id: Int, request: UpdateBookmarkRequestDTO): BookmarkResponseDTO =
        answer("update") {
            val mark = marks[id] ?: throw HttpException(404, "Could not edit bookmark")
            request.url?.let(::byUrl)?.let { same ->
                if (placesOf(same).isEmpty()) {
                    // To make room for the address, also if it is this very one.
                    erase(same)
                    if (same.id == id) return@answer ok(null)
                } else if (same.id != id) {
                    throw HttpException(400, "Bookmark already exists")
                }
            }
            change(id) {
                it.copy(
                    url = request.url?.let(::normal) ?: it.url,
                    title = request.title ?: it.title,
                    description = request.description ?: it.description,
                    tags = request.tags?.toSet() ?: it.tags
                )
            }
            request.folders?.let { wanted ->
                val targets = wanted.filter { it == ROOT || it in folders }
                if (targets.isEmpty()) {
                    erase(mark)
                    return@answer ok(null)
                }
                change(id) { it.copy(places = targets.associateWith { true }) }
            }
            ok(marks[id])
        }

    private fun erase(mark: Mark) {
        marks.remove(mark.id)
        erased += mark
    }

    override suspend fun addBookmarkToFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO = answer("put in") {
        if (bookmarkId !in marks || (folderId != ROOT && folderId !in folders)) throw HttpException(404, "Not found")
        change(bookmarkId) { it.copy(places = it.places + (folderId to true)) }
        ok(null)
    }

    override suspend fun removeBookmarkFromFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO =
        answer("take out") {
            if (marks[bookmarkId]?.places?.get(folderId) != true) throw HttpException(404, "Not found")
            change(bookmarkId) { it.copy(places = it.places + (folderId to false)) }
            ok(null)
        }

    // ==================== Folders ====================

    override suspend fun getFolderHierarchy(root: Int, layers: Int?): FolderResponseDTO = answer("folders") {
        fun inside(parent: Int): List<FolderDTO> = liveFolders().filter { it.parent == parent }.map {
            FolderDTO(it.id, it.title, it.parent, userId = it.owner, children = inside(it.id))
        }
        FolderResponseDTO(status = "success", data = inside(root))
    }

    override suspend fun createFolder(request: CreateFolderRequestDTO): FolderResponseDTO = answer("create folder") {
        if (request.parentFolder != ROOT && request.parentFolder !in folders) {
            throw HttpException(400, "Could not find parent folder")
        }
        val id = addFolder(request.title, request.parentFolder)
        FolderResponseDTO(status = "success", item = FolderDTO(id, request.title, request.parentFolder, userId = ME))
    }

    override suspend fun updateFolder(id: Int, request: UpdateFolderRequestDTO): FolderResponseDTO =
        answer("update folder") {
            val folder = folders[id] ?: throw HttpException(404, "Not found")
            val changed = folder.copy(
                title = request.title ?: folder.title,
                parent = request.parentFolder ?: folder.parent
            )
            folders[id] = changed
            FolderResponseDTO(
                status = "success", item = FolderDTO(id, changed.title, changed.parent, userId = "alice")
            )
        }

    override suspend fun deleteFolder(id: Int): FolderResponseDTO = answer("delete folder") {
        if (id in folders) deleting { trashFolder(id) }
        FolderResponseDTO(status = "success")
    }

    override suspend fun getFolderHash(folderId: Int, fields: List<String>): FolderHashResponseDTO = answer("hash") {
        val content = liveMarks().sortedBy { it.id }.map { mark ->
            listOf(mark.id, mark.url, mark.title, mark.description, mark.tags.sorted(), placesOf(mark).sorted())
        }
        FolderHashResponseDTO(status = "success", data = "$content ${liveFolders().sortedBy { it.id }}")
    }

    // ==================== Tags ====================

    override suspend fun getTags(): List<String> = answer("tags") { tags().toList() }

    /** One that nobody has is also a success. */
    override suspend fun renameTag(
        oldTag: String,
        request: RenameTagRequestDTO
    ): TagResponseDTO = answer("rename tag") {
        changeTag(oldTag, request.name)
        TagResponseDTO(status = "success")
    }

    override suspend fun deleteTag(tag: String): TagResponseDTO = answer("delete tag") {
        changeTag(tag, null)
        TagResponseDTO(status = "success")
    }

    fun changeTag(old: String, new: String?) = marks.values.filter { old in it.tags }.forEach { mark ->
        change(mark.id) { it.copy(tags = it.tags - old + setOfNotNull(new)) }
    }
}
