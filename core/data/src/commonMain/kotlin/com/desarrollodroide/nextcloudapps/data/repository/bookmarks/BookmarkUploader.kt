package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeFolderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.flattenToEntities
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.repository.notes.neverReachedTheServer
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateFolderRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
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

    suspend fun named(title: String, parent: Int): List<BookmarkFolderEntity> =
        all().values.filter { it.title == title && it.parentFolder == parent }

    suspend fun highestId(): Int = all().keys.maxOrNull() ?: 0

    suspend fun isEmpty(folderId: Int): Boolean =
        all().values.none { it.parentFolder == folderId } &&
            api.getBookmarks(folder = folderId, limit = 1).data?.isEmpty() == true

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
    private val folderDao: BookmarkFolderDao,
    private val tagDao: BookmarkTagDao,
    private val signOutGuard: SignOutGuard,
    private val now: () -> Long
) {
    private val logger = Logger.withTag("BookmarkUploader")

    /** @property isInItsFolder false if it could not be where it had to, and has been left without a folder. */
    class Created(val row: BookmarkEntity, val isInItsFolder: Boolean)

    /**
     * Creates it, or joins it to the one the server has with the same address: also the one it made the first time, if
     * the answer was lost. What has been changed meanwhile is left waiting on top: see [uploadTheRest].
     *
     * @param orInRoot if the server refuses it in its folder, it is created without one.
     * @return null if there is nothing new: it has been deleted meanwhile, or the server says nothing.
     */
    suspend fun create(bookmark: BookmarkEntity, folders: ServerFolders, orInRoot: Boolean): Created? {
        val wanted = bookmark.folderIds.ifEmpty { listOf(ROOT_FOLDER) }
        // In one that is gone, or in its trash, nobody would see it.
        val there = wanted.filter { folders.has(it) }.ifEmpty { listOf(ROOT_FOLDER) }
        val (made, target) = try {
            send(bookmark, there) to there
        } catch (e: HttpException) {
            if (!orInRoot || !e.isServerRejection() || there == listOf(ROOT_FOLDER)) throw e
            send(bookmark, listOf(ROOT_FOLDER)) to listOf(ROOT_FOLDER)
        }
        if (made == null) return null
        // It can be one that was already there, in more folders.
        val row = made.toEntity(bookmark.accountId).copy(folders = encodeFolderIds(made.folders.ifEmpty { target }))
        val isJoined = signOutGuard.save {
            UploadedIds.record(UploadedIds.BOOKMARKS, bookmark.id, row.id)
            bookmarkDao.replacePendingBookmark(bookmark, row).also {
                // It goes on with the id it had.
                if (!it) UploadedIds.record(UploadedIds.BOOKMARKS, bookmark.id, bookmark.id)
            }
        }
        return Created(if (isJoined) row else bookmark, isInItsFolder = target == wanted)
    }

    private suspend fun send(bookmark: BookmarkEntity, folders: List<Int>): Bookmark? {
        bookmarkDao.markBookmarkSent(bookmark.id, bookmark.accountId, sentAt = bookmark.sentAt ?: now())
        if (bookmarkDao.getBookmarkById(bookmark.id, bookmark.accountId) == null) return null
        return try {
            api.createBookmark(bookmark.createRequest(folders).toDTO()).item?.toDomain()
        } catch (e: Exception) {
            if (e.isServerRejection() || (bookmark.sentAt == null && e.neverReachedTheServer())) {
                bookmarkDao.markBookmarkSent(bookmark.id, bookmark.accountId, sentAt = null)
            }
            throw e
        }
    }

    /**
     * What has been done to a bookmark while it was going up. There is only one upload of each at a time: of two at
     * once, the first could get there the last, and moving it would take out of the trash what has just been deleted.
     */
    suspend fun uploadTheRest(bookmarkId: Int, accountId: String, me: String, folders: ServerFolders): UiMessage? {
        var last: BookmarkEntity? = null
        while (true) {
            val row = bookmarkDao.getBookmarkById(bookmarkId, accountId)?.takeIf { it != last } ?: return null
            last = row
            when (row.syncStatus) {
                BookmarksSyncStatus.PENDING_UPDATE -> {
                    if (row.folderIds.any { it.isTemporaryFolder() } || tagDao.isAnyWaiting(row)) return null
                    uploadEdit(row, me, folders)?.let { return it }
                }
                BookmarksSyncStatus.PENDING_DELETE -> return uploadDeletion(row, me)
                BookmarksSyncStatus.PENDING_CREATE, BookmarksSyncStatus.SYNCED -> return null
            }
        }
    }

    /**
     * Sends it to the trash of the server and off the device. If the server does not let it, it comes back, with what
     * was waiting to go up.
     */
    suspend fun uploadDeletion(bookmark: BookmarkEntity, me: String): UiMessage? = try {
        moveToTrash(bookmark, me)
        bookmarkDao.deleteBookmark(bookmark.id, bookmark.accountId)
        null
    } catch (e: HttpException) {
        // Somebody else's read-only folder, for example. It is not fixed by trying again.
        if (!e.isServerRejection()) throw e
        logger.w(e) { "The server refuses to delete bookmark ${bookmark.id}" }
        val isEdited = bookmark.id > 0 && bookmark.pendingFields != null
        val before = if (isEdited) BookmarksSyncStatus.PENDING_UPDATE else BookmarksSyncStatus.SYNCED
        signOutGuard.save {
            val isHere = bookmarkDao.getBookmarkById(bookmark.id, bookmark.accountId) != null
            if (isHere) bookmarkDao.upsertBookmark(bookmark.copy(syncStatus = before))
        }
        UiMessage.REASON_NOT_ALLOWED
    }

    /** @param me the id of the user on the server. */
    suspend fun uploadEdit(sent: BookmarkEntity, me: String, folders: ServerFolders): UiMessage? {
        val request = sent.pendingUpdateRequest()
        return try {
            val targets = request.folders
            when {
                // To make room for the address, the server deletes FOR GOOD the one in its trash that has it. It can
                // be this very one.
                request.url != null && find(sent.id) == null ->
                    undo(sent, UiMessage.REASON_GONE, listOf(request.copy(url = null)))
                targets == null -> save(sent, request)
                // The server deletes FOR GOOD a bookmark that is taken to a folder that does not exist, and answers that
                // all went well. To one that is in its trash it does take it, where nobody will see it.
                targets.any { !folders.has(it) } ->
                    undo(sent, UiMessage.REASON_FOLDER_GONE, listOf(request, request.copy(url = null)))
                targets.all { folders.ownerOf(it, me) == (sent.userId ?: me) } -> save(sent, request)
                else -> moveToAnotherOwner(sent, request, targets)
            }
        } catch (e: HttpException) {
            if (!e.isServerRejection()) throw e
            logger.w(e) { "The server refuses the change of bookmark ${sent.id}" }
            val isAddress = request.url != null && e.statusCode == 400
            undo(
                sent,
                if (isAddress) UiMessage.REASON_URL_REFUSED else UiMessage.REASON_NOT_ALLOWED,
                // It does not say what it refuses: with a folder too, it can be any of the two.
                listOfNotNull(request.takeIf { it.folders != null }, request.copy(url = null).takeIf { it != request })
            )
        }
    }

    private suspend fun save(sent: BookmarkEntity, request: UpdateBookmarkRequest): UiMessage? {
        val saved = api.updateBookmark(sent.id, request.toDTO()).item
        // It also takes the change of one that is in its trash, where it is in no folder. No list brings that one.
        if (saved != null && saved.folders.isEmpty() && find(sent.id) == null) {
            bookmarkDao.undoRefused(sent, server = null)
            return UiMessage.REASON_GONE
        }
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
        if (stuck > 0) return undo(sent, UiMessage.REASON_ORIGINAL_STAYS)
        // The copy has another id: it comes with the next download of the list.
        bookmarkDao.undoRefused(sent, server = null)
        return null
    }

    /**
     * Leaves the bookmark as the server has it.
     *
     * @param rest what the server has no reason to refuse, or can have none: the first one it takes is saved anyway, in
     *   the folder where the bookmark is.
     */
    private suspend fun undo(
        sent: BookmarkEntity,
        reason: UiMessage,
        rest: List<UpdateBookmarkRequest> = emptyList()
    ): UiMessage {
        for (request in rest.mapNotNull { it.withoutFolders() }.distinct()) {
            try {
                api.updateBookmark(sent.id, request.toDTO())
                break
            } catch (e: HttpException) {
                if (!e.isServerRejection()) throw e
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

    /**
     * The one the server made when the answer was lost. Only if it is certain: one of the same user, made at that
     * moment, and not one that is here with its own id. Nobody has deleted any other one with that address.
     */
    private suspend fun findSent(bookmark: BookmarkEntity, me: String): Bookmark? {
        if (bookmark.sentAt == null) return null
        return api.getBookmarks(url = bookmark.url).data.orEmpty().map { it.toDomain() }.firstOrNull {
            it.userId == me && it.toEntity(bookmark.accountId).copy(lastmodified = null).isMadeFor(bookmark) &&
                bookmarkDao.getBookmarkById(it.id, bookmark.accountId) == null
        }
    }

    private fun UpdateBookmarkRequest.withoutFolders(): UpdateBookmarkRequest? =
        copy(folders = null).takeIf { it != UpdateBookmarkRequest() }

    /**
     * Sends a bookmark to the trash, taking it out of all its folders: `DELETE /bookmark/{id}` would delete it for good.
     */
    private suspend fun moveToTrash(bookmark: BookmarkEntity, me: String) {
        // The row may not say where it is: it can have been moved on the web, or here without a connection.
        val there = (if (bookmark.id < 0) findSent(bookmark, me) else find(bookmark.id)) ?: return
        for (folderId in there.folders) {
            try {
                api.removeBookmarkFromFolder(folderId, there.id)
            } catch (e: HttpException) {
                if (e.statusCode != 404) throw e // 404 = it is no longer in that folder
            }
        }
    }

    /**
     * Creates it on the server, or joins it to the one it made when the answer was lost: asked again, it would make
     * another one with the same name.
     *
     * @return null if there is nothing new: it has been deleted meanwhile, or the server says nothing.
     */
    suspend fun create(folder: BookmarkFolderEntity, folders: ServerFolders, me: String): BookmarkFolderEntity? {
        val highestId = folders.highestId()
        findSent(folder, folders, me)?.let { return adoptFolder(folder, it, folders) }

        folderDao.markFolderSent(folder.id, folder.accountId, sentAfter = highestId)
        if (folderDao.getFolderById(folder.id, folder.accountId) == null) return null
        val made = try {
            val request = CreateFolderRequest(title = folder.title, parentFolder = folder.placeIn(folders))
            api.createFolder(request.toDTO()).item?.toDomain()
        } catch (e: Exception) {
            if (e.isServerRejection() || e.neverReachedTheServer()) {
                folderDao.markFolderSent(folder.id, folder.accountId, sentAfter = null)
            }
            throw e
        }
        return made?.let { adoptFolder(folder, it.toEntity(folder.accountId), folders) }
    }

    /** Inside one that is gone, or in the trash of the server, nobody would see it: then, in the root. */
    private suspend fun BookmarkFolderEntity.placeIn(folders: ServerFolders): Int =
        parentFolder.takeIf { folders.has(it) } ?: ROOT_FOLDER

    /** The one the server made when the answer was lost. Null if it is not certain which one it is. */
    private suspend fun findSent(
        folder: BookmarkFolderEntity,
        folders: ServerFolders,
        me: String
    ): BookmarkFolderEntity? {
        val sentAfter = folder.sentAfter ?: return null
        return folders.named(folder.title, folder.placeIn(folders)).filter { it.id > sentAfter }.singleOrNull()
            ?.takeIf { it.userId == me && folderDao.getFolderById(it.id, folder.accountId) == null }
            ?.copy(accountId = folder.accountId)
    }

    suspend fun uploadEdit(sent: BookmarkFolderEntity, folders: ServerFolders): UiMessage? {
        val request = sent.pendingUpdateRequest()
        val parent = request.parentFolder
        // The server would take it to a folder that is in its trash, with everything inside.
        if (parent != null && !folders.has(parent)) return leaveInPlace(sent, folders, UiMessage.REASON_PARENT_GONE)
        // Only here if somebody has moved them on the web: the server would leave both out of the tree.
        if (parent != null && folders.isInside(parent, sent.id)) {
            return leaveInPlace(sent, folders, UiMessage.REASON_INSIDE_ITSELF)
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

    /** The folder cannot go where it was moved. If it also has a new name, that is saved. */
    private suspend fun leaveInPlace(
        sent: BookmarkFolderEntity,
        folders: ServerFolders,
        reason: UiMessage
    ): UiMessage {
        val name = sent.pendingUpdateRequest().copy(parentFolder = null)
        val server = folders.find(sent.id)
        if (name.title != null && server != null) {
            try {
                api.updateFolder(sent.id, name.toDTO())
                folders.add(server.copy(title = sent.title))
            } catch (e: HttpException) {
                if (!e.isServerRejection()) throw e
            }
        }
        return undo(sent, folders, reason)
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
    suspend fun delete(folders: List<BookmarkFolderEntity>, me: String): List<BookmarkFolderEntity> {
        val (withoutAnswer, known) = folders.partition { it.id.isTemporaryFolder() }
        withoutAnswer.forEach { folder ->
            val there = ServerFolders(api)
            // With something inside, somebody is already using it.
            findSent(folder, there, me)?.takeIf { there.isEmpty(it.id) }?.let { api.deleteFolder(it.id) }
            folderDao.deleteFolder(folder.id, folder.accountId)
        }
        return if (known.isEmpty()) emptyList() else deleteKnown(known)
    }

    private suspend fun deleteKnown(folders: List<BookmarkFolderEntity>): List<BookmarkFolderEntity> {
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
    private suspend fun adoptFolder(
        sent: BookmarkFolderEntity,
        server: BookmarkFolderEntity,
        folders: ServerFolders
    ): BookmarkFolderEntity {
        folders.add(server)
        signOutGuard.save {
            // First the id: whoever has the folder open looks for it as soon as the row changes.
            UploadedIds.record(UploadedIds.BOOKMARK_FOLDERS, sent.id, server.id)
            folderDao.replacePendingFolder(sent, server)
            bookmarkDao.getAllBookmarks(sent.accountId).filter { sent.id in it.folderIds }.forEach { bookmark ->
                val inside = bookmark.folderIds.map { if (it == sent.id) server.id else it }
                bookmarkDao.upsertBookmark(bookmark.copy(folders = encodeFolderIds(inside)))
            }
            folderDao.getFolders(sent.accountId).filter { it.parentFolder == sent.id }.forEach {
                folderDao.upsertFolder(it.copy(parentFolder = server.id))
            }
        }
        return server
    }

    /**
     * Takes a folder and the ones inside it off the device.
     *
     * With one of the server go its bookmarks, as there: they come back if the folder is restored. With one that never
     * left the device there would be nothing to restore, so its bookmarks stay without a folder, and so does what has not
     * been uploaded yet.
     */
    suspend fun forgetFolder(accountId: String, folderId: Int) = signOutGuard.save {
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
                // Changed or deleted: the queue asks the server, where it can be somewhere else.
                bookmark.syncStatus != BookmarksSyncStatus.SYNCED -> Unit
                else -> bookmarkDao.deleteBookmark(bookmark.id, accountId)
            }
        }
        folderDao.deleteFoldersByIds(accountId, gone.toList())
        // One whose answer was lost can be on the server, and has to be deleted there too.
        all.filter { it.id in gone && it.id.isTemporaryFolder() && it.sentAfter != null }
            .forEach { folderDao.upsertFolder(it.copy(syncStatus = BookmarksSyncStatus.PENDING_DELETE)) }
    }

    /** Then the server does not have it in that folder, and deleting the folder there has not taken it away. */
    private fun BookmarkEntity.wasPutThereOffline(): Boolean = when (syncStatus) {
        BookmarksSyncStatus.PENDING_CREATE -> true
        BookmarksSyncStatus.PENDING_UPDATE -> touchedFields()?.contains("folders") ?: true
        else -> false
    }
}
