package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeFolderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.flattenToEntities
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.network.mapper.toDTO
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

internal const val ROOT_FOLDER = -1

/** A folder created offline that the server does not know yet. */
internal fun Int.isTemporaryFolder(): Boolean = this < 0 && this != ROOT_FOLDER

/**
 * The folders of the server, read the first time they are needed. The ones in its trash are not here, although the
 * server goes on answering for them one by one.
 */
internal class ServerFolders(private val api: BookmarksApi) {
    private var byId: MutableMap<Int, BookmarkFolderEntity>? = null

    private suspend fun all(): MutableMap<Int, BookmarkFolderEntity> = byId ?: run {
        // Without a list it is not known what there is, which is not the same as there being nothing.
        val tree = api.getFolderHierarchy(root = ROOT_FOLDER, layers = null).data
            ?: throw IllegalStateException("The server did not say which folders there are")
        tree.map { it.toDomain() }.flattenToEntities(accountId = "").associateByTo(mutableMapOf()) { it.id }
            .also { byId = it }
    }

    suspend fun find(folderId: Int): BookmarkFolderEntity? = all()[folderId]

    suspend fun has(folderId: Int): Boolean = folderId == ROOT_FOLDER || find(folderId) != null

    suspend fun ownerOf(folderId: Int, me: String): String = find(folderId)?.userId ?: me

    /** Whether [folderId] is [ancestor] or hangs from it, at whatever depth. */
    suspend fun isInside(folderId: Int, ancestor: Int): Boolean =
        generateSequence(all()[folderId]) { byId?.get(it.parentFolder) }.any { it.id == ancestor }

    fun add(folder: BookmarkFolderEntity) {
        byId?.put(folder.id, folder)
    }
}

/**
 * Takes to the server what has been changed in a bookmark or a folder that it already has. The repository uses it with
 * what has just been changed, and the queue with what was left for later.
 *
 * Each function returns why the server did not accept the change, once it is undone on the device, or null if all went
 * well. Any other failure is thrown: the row is still waiting.
 */
internal class BookmarkUploader(
    private val api: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val folderDao: BookmarkFolderDao
) {
    private val logger = Logger.withTag("BookmarkUploader")

    /** @param me the user name of the account. */
    suspend fun uploadEdit(sent: BookmarkEntity, me: String, folders: ServerFolders): UiMessage? {
        val request = sent.pendingUpdateRequest()
        return try {
            val targets = request.folders
            when {
                targets == null -> save(sent, request)
                // The server deletes FOR GOOD a bookmark that is taken to a folder that does not exist, and answers that
                // all went well. To one that is in its trash it does take it, where nobody will see it.
                targets.any { !folders.has(it) } -> undo(sent, request, UiMessage.REASON_FOLDER_GONE)
                targets.all { folders.ownerOf(it, me) == (sent.userId ?: me) } -> save(sent, request)
                else -> moveToAnotherOwner(sent, request, targets)
            }
        } catch (e: HttpException) {
            if (!e.isServerRejection()) throw e
            logger.w(e) { "The server refuses the change of bookmark ${sent.id}" }
            undo(
                sent, request,
                if (request.url != null && e.statusCode == 400) {
                    UiMessage.REASON_URL_REFUSED
                } else {
                    UiMessage.REASON_NOT_ALLOWED
                }
            )
        }
    }

    private suspend fun save(sent: BookmarkEntity, request: UpdateBookmarkRequest): UiMessage? {
        api.updateBookmark(sent.id, request.toDTO())
        bookmarkDao.markUploaded(sent)
        return null
    }

    /**
     * Each bookmark belongs to the owner of its folder. Asked to change the folders, the server refuses to take one of
     * mine to a shared folder, and one of somebody else's it deletes, for its owner too. So it is copied there, which
     * makes a new bookmark, and then it is taken out of where it was.
     */
    private suspend fun moveToAnotherOwner(
        sent: BookmarkEntity,
        request: UpdateBookmarkRequest,
        targets: List<Int>
    ): UiMessage? {
        request.withoutFolders()?.let { api.updateBookmark(sent.id, it.toDTO()) }
        // Not the ones of the row, which are already the new ones.
        val current = api.getBookmark(sent.id).item?.toDomain()?.folders.orEmpty()
        (targets - current.toSet()).forEach { api.addBookmarkToFolder(it, sent.id) }
        val stuck = (current - targets.toSet()).count { folderId ->
            try {
                api.removeBookmarkFromFolder(folderId, sent.id)
                false
            } catch (e: HttpException) {
                if (!e.isServerRejection()) throw e
                e.statusCode != 404
            }
        }
        if (stuck > 0) return undo(sent, request.copy(folders = null), UiMessage.REASON_ORIGINAL_STAYS)
        // The copy has another id: it comes with the next download of the list.
        bookmarkDao.undoRefused(sent, server = null)
        return null
    }

    /** Leaves the bookmark as the server has it. What it has no reason to refuse is saved anyway. */
    private suspend fun undo(sent: BookmarkEntity, request: UpdateBookmarkRequest, reason: UiMessage): UiMessage {
        if (request.url != null || request.folders != null) {
            val text = request.withoutFolders()?.copy(url = null)?.takeIf { it != UpdateBookmarkRequest() }
            if (text != null) {
                try {
                    api.updateBookmark(sent.id, text.toDTO())
                } catch (e: HttpException) {
                    if (!e.isServerRejection()) throw e
                }
            }
        }
        val server = find(sent.id)
        bookmarkDao.undoRefused(sent, server?.toEntity(sent.accountId))
        return if (server == null) UiMessage.REASON_GONE else reason
    }

    /** Null if it has been deleted. In the trash it is still found, but in no folder. */
    private suspend fun find(bookmarkId: Int): Bookmark? = try {
        api.getBookmark(bookmarkId).item?.toDomain()?.takeIf { it.folders.isNotEmpty() }
    } catch (e: HttpException) {
        if (e.statusCode != 404) throw e
        null
    }

    private fun UpdateBookmarkRequest.withoutFolders(): UpdateBookmarkRequest? =
        copy(folders = null).takeIf { it != UpdateBookmarkRequest() }

    /**
     * Sends a bookmark to the trash, taking it out of all its folders: `DELETE /bookmark/{id}` would delete it for good.
     */
    suspend fun moveToTrash(bookmark: BookmarkEntity) {
        // If it was also moved and that did not go up, the row says where it was going and not where it is.
        val moved = bookmark.pendingFields != null && "folders" in bookmark.touchedFields().orEmpty()
        val folderIds = if (moved) find(bookmark.id)?.folders.orEmpty() else bookmark.folderIds.ifEmpty { listOf(ROOT_FOLDER) }
        for (folderId in folderIds) {
            try {
                api.removeBookmarkFromFolder(folderId, bookmark.id)
            } catch (e: HttpException) {
                if (e.statusCode != 404) throw e // 404 = it is no longer in that folder
            }
        }
    }

    /** @param request what has to be changed; the row does not say which of the two things it was. */
    suspend fun uploadEdit(sent: BookmarkFolderEntity, request: UpdateFolderRequest, folders: ServerFolders): UiMessage? {
        val parent = request.parentFolder
        // The server would take it to a folder that is in its trash, with everything inside.
        if (parent != null && !folders.has(parent)) return undo(sent, folders, UiMessage.REASON_PARENT_GONE)
        // Only here if somebody has moved them on the web: the server would leave both out of the tree.
        if (parent != null && folders.isInside(parent, sent.id)) {
            return undo(sent, folders, UiMessage.REASON_INSIDE_ITSELF)
        }
        return try {
            api.updateFolder(sent.id, request.toDTO())
            folderDao.markUploaded(sent)
            null
        } catch (e: HttpException) {
            if (!e.isServerRejection()) throw e
            logger.w(e) { "The server refuses the change of folder ${sent.id}" }
            undo(sent, folders, UiMessage.REASON_NOT_ALLOWED)
        }
    }

    /** Leaves the folder as the server has it. */
    private suspend fun undo(sent: BookmarkFolderEntity, folders: ServerFolders, reason: UiMessage): UiMessage {
        val server = folders.find(sent.id)
        if (server == null) {
            forgetFolder(sent.accountId, sent.id)
            return UiMessage.REASON_GONE
        }
        folderDao.undoRefused(sent, server.copy(accountId = sent.accountId))
        return reason
    }

    /**
     * Deletes [folders] on the server and here.
     *
     * The server answers that all went well also when it does not let the folder be deleted, so it is checked.
     *
     * @return the ones that are still there. They are back on the device.
     */
    suspend fun delete(folders: List<BookmarkFolderEntity>): List<BookmarkFolderEntity> {
        folders.forEach {
            try {
                api.deleteFolder(it.id)
            } catch (e: HttpException) {
                if (!e.isServerRejection()) throw e
            }
        }
        val left = ServerFolders(api)
        return folders.filter { folder ->
            val server = left.find(folder.id)
            if (server == null) {
                forgetFolder(folder.accountId, folder.id)
            } else {
                logger.w { "The server does not let folder ${folder.id} be deleted" }
                folderDao.undoRefused(folder, server.copy(accountId = folder.accountId))
            }
            server != null
        }
    }

    /** A folder created offline has its real id: what was put inside it meanwhile points at the temporary one. */
    suspend fun adoptFolder(sent: BookmarkFolderEntity, server: BookmarkFolderEntity) {
        // First the id: whoever has the folder open looks for it as soon as the row changes.
        UploadedIds.record(UploadedIds.BOOKMARK_FOLDERS, sent.id, server.id)
        folderDao.replacePendingFolder(sent, server)
        bookmarkDao.getAllBookmarks(sent.accountId).filter { sent.id in it.folderIds }.forEach { bookmark ->
            val folders = bookmark.folderIds.map { if (it == sent.id) server.id else it }
            bookmarkDao.upsertBookmark(bookmark.copy(folders = encodeFolderIds(folders)))
        }
        folderDao.getFolders(sent.accountId).filter { it.parentFolder == sent.id }.forEach {
            folderDao.upsertFolder(it.copy(parentFolder = server.id))
        }
    }

    /**
     * Takes a folder and the ones inside it off the device.
     *
     * With one of the server go its bookmarks, as there: they come back if the folder is restored. With one that never
     * left the device there would be nothing to restore, so its bookmarks stay without a folder, and so does what has not
     * been uploaded yet.
     */
    suspend fun forgetFolder(accountId: String, folderId: Int) {
        val temporary = folderId.isTemporaryFolder()
        val all = folderDao.getFolders(accountId)
        val gone = mutableSetOf(folderId)
        val toCheck = ArrayDeque(listOf(folderId))
        while (toCheck.isNotEmpty()) {
            val parent = toCheck.removeFirst()
            all.filter { it.parentFolder == parent && it.id !in gone }.forEach { child ->
                if (child.id.isTemporaryFolder() == temporary) {
                    gone += child.id
                    toCheck += child.id
                } else {
                    folderDao.upsertFolder(child.copy(parentFolder = ROOT_FOLDER))
                }
            }
        }
        bookmarkDao.getAllBookmarks(accountId).forEach { bookmark ->
            val folders = bookmark.folderIds
            val left = folders.filterNot { it in gone }
            when {
                left.size == folders.size -> Unit
                left.isNotEmpty() -> bookmarkDao.upsertBookmark(bookmark.copy(folders = encodeFolderIds(left)))
                temporary || bookmark.wasPutThereOffline() -> bookmarkDao.upsertBookmark(
                    bookmark.copy(folders = encodeFolderIds(listOf(ROOT_FOLDER)))
                )
                else -> bookmarkDao.deleteBookmark(bookmark.id, accountId)
            }
        }
        folderDao.deleteFoldersByIds(accountId, gone.toList())
    }

    /** Then the server does not have it in that folder, and deleting the folder there has not taken it away. */
    private fun BookmarkEntity.wasPutThereOffline(): Boolean = when (syncStatus) {
        BookmarksSyncStatus.PENDING_CREATE -> true
        BookmarksSyncStatus.PENDING_UPDATE -> touchedFields()?.contains("folders") ?: true
        else -> false
    }
}
