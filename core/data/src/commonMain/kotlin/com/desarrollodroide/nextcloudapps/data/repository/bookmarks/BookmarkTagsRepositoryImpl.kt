package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeTags
import com.desarrollodroide.nextcloudapps.data.database.mappers.serverNames
import com.desarrollodroide.nextcloudapps.data.database.mappers.tagList
import com.desarrollodroide.nextcloudapps.data.database.mappers.toBookmarkTagEntity
import com.desarrollodroide.nextcloudapps.data.sync.InFlightUploads
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarkTagsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.mapper.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class BookmarkTagsRepositoryImpl(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkTagDao: BookmarkTagDao,
    private val signOutGuard: SignOutGuard
) : BookmarkTagsRepository {

    private val logger = Logger.withTag("BookmarkTagsRepository")

    override suspend fun getTags(
        account: NextcloudAccount
    ): Result<List<String>> {
        val accId = account.bookmarksId
        val session = signOutGuard.begin()
        return try {
            val serverTags = bookmarksApi.getTags()
            session.save {
                try {
                    reconcileTagCache(accId, serverTags)
                } catch (e: Exception) {
                    logger.w(e) { "Failed to cache tags" }
                }
            }
            // Return the reconciled local view so optimistic offline renames/deletes stay reflected.
            Result.success(cachedTagNames(accId))
        } catch (e: Exception) {
            // Offline: serve the Room cache so the sidebar (and optimistic edits) survive.
            val cached = cachedTagNames(accId)
            if (cached.isNotEmpty()) Result.success(cached) else Result.failure(e)
        }
    }

    override suspend fun deleteTag(
        account: NextcloudAccount,
        tag: String
    ): Result<Unit> {
        val id = account.bookmarksId
        val existing = bookmarkTagDao.getTagByName(tag, id)
        // The server still knows this tag by its ORIGINAL names if a rename hasn't drained yet.
        val serverNames = (existing?.serverNames.orEmpty() + tag).distinct()
        // Optimistic (both representations): hide the catalog row and strip the tag from every
        // bookmark's `tags` CSV so counts recompute at once.
        if (existing != null) bookmarkTagDao.markTagPendingDelete(tag, id)
        removeTagFromBookmarks(id, tag)
        logger.d { "🏷️ Optimistic tag delete: $tag" }
        // Another tag is going up: the queue takes this one.
        if (existing != null && InFlightUploads.isInFlight(BOOKMARK_TAGS, ALL_TAGS)) return Result.success(Unit)

        return try {
            InFlightUploads.track(BOOKMARK_TAGS, ALL_TAGS) { serverNames.forEach { bookmarksApi.deleteTag(it) } }
            bookmarkTagDao.deleteTag(tag, id) // confirmed → hard-delete the local row
            Result.success(Unit)
        } catch (e: Exception) {
            // Stay soft-deleted (hidden); the SyncManager retries the delete later.
            logger.w(e) { "Failed to delete tag online, kept PENDING_DELETE" }
            Result.success(Unit)
        }
    }

    override suspend fun renameTag(
        account: NextcloudAccount,
        oldTag: String,
        newTag: String
    ): Result<Unit> {
        val id = account.bookmarksId
        // Reusing a name that already holds a queued offline op would silently drop it: the catalog
        // is one row per name (single syncStatus = last-write-wins), so it can't carry both a
        // delete/rename on that name AND this rename into it. Refuse until it drains, rather than
        // lose the queued mutation. (A SYNCED destination is a normal server-side merge → allowed.)
        val destExisting = bookmarkTagDao.getTagByName(newTag, id)
        if (newTag != oldTag && destExisting != null && destExisting.syncStatus != BookmarksSyncStatus.SYNCED) {
            logger.w { "Rename into '$newTag' blocked: it has a pending offline change; sync first." }
            return Result.failure(
                IllegalStateException("Tag '$newTag' has a pending change; sync before reusing its name")
            )
        }
        val existing = bookmarkTagDao.getTagByName(oldTag, id)
        // Preserve the ORIGINAL server names across chained offline renames (X→Y→Z pushes X→Z). The last name is one
        // more: there may already have been a tag with it, or the answer to that rename may have been lost.
        val serverNames = (existing?.serverNames.orEmpty() + oldTag).distinct()
        val originalName = serverNames.first()
        // Optimistic (both representations): swap the catalog row (name is the PK) and rewrite the
        // tag inside every bookmark's `tags` CSV. Bookmark rows keep their syncStatus — the server
        // rename fans out on its own, so we must NOT re-push each bookmark.
        val renamed = BookmarkTagEntity(
            name = newTag,
            accountId = id,
            syncStatus = BookmarksSyncStatus.PENDING_UPDATE,
            pendingOldName = encodeTags(serverNames)
        )
        bookmarkTagDao.renamePendingTag(oldTag, id, renamed)
        rewriteTagInBookmarks(id, oldTag, newTag)
        logger.d { "🏷️ Optimistic tag rename: $oldTag → $newTag" }
        // Another tag is going up: the queue takes this one.
        if (InFlightUploads.isInFlight(BOOKMARK_TAGS, ALL_TAGS)) return Result.success(Unit)

        val session = signOutGuard.begin()
        return try {
            InFlightUploads.track(BOOKMARK_TAGS, ALL_TAGS) {
                (serverNames - newTag).forEach { bookmarksApi.renameTag(it, RenameTagRequest(name = newTag).toDTO()) }
            }

            // The server answers `{"status":"success"}` EVEN IF it renamed nothing. It happens when the
            // bookmarks that carry the tag belong to ANOTHER user and are only seen through a shared folder:
            // `PUT /tag/{old}` looks in the caller's bookmarks and finds none. So the tags are read again.
            val serverTags = runCatching { bookmarksApi.getTags() }.getOrNull()
            // Renamed again or deleted meanwhile: what the user has done last waits for the queue.
            if (bookmarkTagDao.getTagByName(newTag, id) != renamed) return Result.success(Unit)
            if (serverTags != null && newTag !in serverTags) {
                logger.w { "The server accepted the rename '$originalName'→'$newTag' but did not apply it" }
                // Undo the optimistic write so the screen does not lie.
                val original = BookmarkTagEntity(
                    name = originalName,
                    accountId = id,
                    syncStatus = BookmarksSyncStatus.SYNCED,
                    pendingOldName = null
                )
                session.save {
                    bookmarkTagDao.renamePendingTag(newTag, id, original)
                    rewriteTagInBookmarks(id, newTag, originalName)
                }
                return Result.failure(
                    NotPossibleException(UiMessage.TAG_STILL_THERE.text(originalName))
                )
            }

            bookmarkTagDao.markTagAsSynced(newTag, id)
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Failed to rename tag online, kept PENDING_UPDATE" }
            Result.success(Unit)
        }
    }

    /** Reconciled local tag names for the sidebar (excludes tags soft-deleted offline). */
    private suspend fun cachedTagNames(accId: String): List<String> =
        bookmarkTagDao.getTags(accId)
            .filter { it.syncStatus != BookmarksSyncStatus.PENDING_DELETE }
            .map { it.name }

    /**
     * Merge the server tag list into the Room catalog without clobbering pending local edits:
     * never re-add a tag shadowed by a pending rename/delete (anti-clobber), and drop SYNCED rows
     * the server no longer has (another client deleted them), while leaving pending rows to drain.
     */
    private suspend fun reconcileTagCache(accId: String, serverTags: List<String>) {
        val protected = bookmarkTagDao.getPendingTags(accId)
            .flatMap { it.serverNames + it.name }
            .toSet()
        bookmarkTagDao.upsertTags(
            serverTags.filter { it !in protected }.map { it.toBookmarkTagEntity(accId) }
        )
        val serverSet = serverTags.toSet()
        bookmarkTagDao.getTags(accId).forEach { row ->
            if (row.syncStatus == BookmarksSyncStatus.SYNCED && row.name !in serverSet) {
                bookmarkTagDao.deleteTag(row.name, accId)
            }
        }
    }

    /** Rewrite a renamed tag across every bookmark's `tags` CSV (the second representation). */
    private suspend fun rewriteTagInBookmarks(accId: String, oldTag: String, newTag: String) {
        bookmarkDao.getAllBookmarks(accId).forEach { bm ->
            val tags = bm.tagList
            if (oldTag in tags) {
                // Dedup in case the new name already tagged this bookmark.
                val rewritten = tags.map { if (it == oldTag) newTag else it }.distinct()
                bookmarkDao.upsertBookmark(bm.copy(tags = encodeTags(rewritten)))
            }
        }
    }

    /** Strip a deleted tag from every bookmark's `tags` CSV (the second representation). */
    private suspend fun removeTagFromBookmarks(accId: String, tag: String) {
        bookmarkDao.getAllBookmarks(accId).forEach { bm ->
            val tags = bm.tagList
            if (tag in tags) {
                bookmarkDao.upsertBookmark(bm.copy(tags = encodeTags(tags.filter { it != tag })))
            }
        }
    }

    override fun observeTags(
        account: NextcloudAccount
    ): Flow<List<String>> {
        val accountId = "${account.username}@${account.serverUrl}"
        return bookmarkTagDao.observeTags(accountId).map { entities ->
            entities.map { it.name }
        }
    }

    // Search operations

    // Quick bookmark creation

    // Offline cache operations
}
