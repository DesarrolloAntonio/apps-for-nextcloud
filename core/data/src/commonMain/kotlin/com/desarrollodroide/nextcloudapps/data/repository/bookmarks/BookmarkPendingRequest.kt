package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeFolderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeTags
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.serverNames
import com.desarrollodroide.nextcloudapps.data.database.mappers.tagList
import com.desarrollodroide.nextcloudapps.data.sync.InFlightUploads
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest

/** The fields of a bookmark changed here and not uploaded yet. `null` = a queued row that does not record them. */
internal fun BookmarkEntity.touchedFields(): Set<String>? =
    pendingFields?.split(",")?.filter { it.isNotBlank() }?.toSet()

/**
 * The PUT of a bookmark with **everything pending and nothing else**: the fields recorded in `pendingFields`,
 * or the whole row if it does not record them.
 *
 * Both the queue and the online save use it. If the online save sent only the field just edited and counted the
 * row as uploaded, a title changed offline would be lost when editing the description.
 */
internal fun BookmarkEntity.pendingUpdateRequest(): UpdateBookmarkRequest {
    val touchedFields = touchedFields()
    fun isTouched(fieldName: String) = touchedFields == null || fieldName in touchedFields
    return UpdateBookmarkRequest(
        url = if (isTouched("url")) url else null,
        title = if (isTouched("title")) title else null,
        description = if (isTouched("description")) description else null,
        tags = if (isTouched("tags")) tagList else null,
        // Without any, the server would delete it for good.
        folders = if (isTouched("folders")) folderIds.ifEmpty { null } else null
    )
}

/** The same for a folder. */
internal fun BookmarkFolderEntity.pendingUpdateRequest(): UpdateFolderRequest {
    val touchedFields = pendingFields?.split(",")
    return UpdateFolderRequest(
        title = title.takeIf { touchedFields == null || "title" in touchedFields },
        parentFolder = parentFolder.takeIf { touchedFields == null || "parent" in touchedFields }
    )
}

/** What makes this folder different from [other], an earlier version of the same one. */
internal fun BookmarkFolderEntity.fieldsChangedSince(other: BookmarkFolderEntity): Set<String> = buildSet {
    if (title != other.title) add("title")
    if (parentFolder != other.parentFolder) add("parent")
}

/**
 * What is sent to save a new bookmark. The server keeps one per address: if it already has this one, it changes it.
 * So what the user has not written is not sent, or it would erase the title and the description that one has. In a new
 * one, the server fills them in with what the page says.
 */
internal fun BookmarkEntity.createRequest(folders: List<Int>) = CreateBookmarkRequest(
    url = url,
    title = title.takeIf { isTitleWritten() },
    description = description.ifBlank { null },
    tags = tagList,
    folders = folders
)

/** The server takes a while to answer, and its clock and the one of the device are not the same. */
private const val SECONDS_BEFORE = 60
private const val SECONDS_AFTER = 120

/**
 * Whether this one, that comes from the server, was made when [row] went out to be created, and was not already there.
 * When in doubt, it was already there: the user can delete one too many, but not bring back what somebody else had.
 */
internal fun BookmarkEntity.isMadeFor(row: BookmarkEntity): Boolean {
    // It gives an old one the date of today when it changes it.
    if (lastmodified != null && lastmodified - added <= JUST_MADE) return true
    val sentAt = row.sentAt ?: return false
    return added in sentAt - SECONDS_BEFORE..sentAt + SECONDS_AFTER
}

private const val JUST_MADE = 2

/**
 * An address as the server writes it, in what it changes most: the name of the site in lower case, and a bar when there
 * is nothing behind it.
 */
internal fun String.asServerAddress(): String {
    val name = substringAfter("://", missingDelimiterValue = "").takeWhile { it !in "/?#" }
    if (name.isEmpty()) return this
    val scheme = substringBefore("://")
    val rest = drop(scheme.length + "://".length + name.length)
    return scheme.lowercase() + "://" + name.lowercase() + if (rest.startsWith("/")) rest else "/$rest"
}

/** Without a title, it shows its address. */
private fun BookmarkEntity.isTitleWritten(): Boolean = title.isNotBlank() && title != url

/** What the user has changed in this row with respect to [other], an earlier version of the same one. */
internal fun BookmarkEntity.fieldsChangedSince(other: BookmarkEntity): Set<String> = buildSet {
    if (url != other.url) add("url")
    if (title != other.title) add("title")
    if (description != other.description) add("description")
    if (tags != other.tags) add("tags")
    if (folders != other.folders) add("folders")
}

internal fun BookmarkEntity.hasTheSameEditAs(sent: BookmarkEntity): Boolean =
    syncStatus == sent.syncStatus && pendingFields == sent.pendingFields && fieldsChangedSince(sent).isEmpty()

internal fun BookmarkFolderEntity.hasTheSameEditAs(sent: BookmarkFolderEntity): Boolean =
    syncStatus == sent.syncStatus && pendingFields == sent.pendingFields && fieldsChangedSince(sent).isEmpty()

/** What the server answered to [sent], with what has been edited in the [row] since then waiting on top. */
internal fun BookmarkEntity.withEditsSince(sent: BookmarkEntity, row: BookmarkEntity): BookmarkEntity {
    val edited = row.fieldsChangedSince(sent) - setOfNotNull("title".takeUnless { row.isTitleWritten() })
    if (edited.isEmpty()) return this
    return copy(
        url = if ("url" in edited) row.url else url,
        serverUrl = url.takeIf { "url" in edited },
        title = if ("title" in edited) row.title else title,
        description = if ("description" in edited) row.description else description,
        // Only what has been put and taken away: the server may have answered with one that already had others.
        tags = if ("tags" in edited) encodeTags(tagList.changedAs(sent.tagList, row.tagList)) else tags,
        folders = if ("folders" in edited) {
            encodeFolderIds(folderIds.changedAs(sent.folderIds, row.folderIds))
        } else {
            folders
        },
        syncStatus = BookmarksSyncStatus.PENDING_UPDATE,
        pendingFields = edited.joinToString(",")
    )
}

private fun <T> List<T>.changedAs(before: List<T>, after: List<T>): List<T> =
    (this - (before - after.toSet()).toSet() + (after - before.toSet())).distinct()

/**
 * [sent] was a new one, and the server has answered with a bookmark that is also [here] with changes that wait to go
 * up: they go on waiting, except for what the user has written in the new one.
 */
internal fun BookmarkEntity.withWaitingEditsOf(here: BookmarkEntity?, sent: BookmarkEntity): BookmarkEntity {
    if (here?.syncStatus != BookmarksSyncStatus.PENDING_UPDATE) return this
    val newer = touchedFields().orEmpty().takeIf { syncStatus == BookmarksSyncStatus.PENDING_UPDATE }.orEmpty()
    val waiting = (here.touchedFields() ?: ALL_FIELDS) - newer - setOfNotNull(
        "title".takeIf { sent.isTitleWritten() },
        "description".takeIf { sent.description.isNotBlank() }
    )
    if (waiting.isEmpty()) return this
    return copy(
        url = if ("url" in waiting) here.url else url,
        serverUrl = if ("url" in waiting) url else serverUrl,
        title = if ("title" in waiting) here.title else title,
        description = if ("description" in waiting) here.description else description,
        tags = if ("tags" in waiting) encodeTags((here.tagList + sent.tagList).distinct()) else tags,
        folders = if ("folders" in waiting) encodeFolderIds((here.folderIds + sent.folderIds).distinct()) else folders,
        syncStatus = BookmarksSyncStatus.PENDING_UPDATE,
        pendingFields = (waiting + newer).joinToString(",")
    )
}

private val ALL_FIELDS = setOf("url", "title", "description", "tags", "folders")

/**
 * Whether the server can still have the address of [new] in a bookmark that has been deleted here, or that has another
 * address here. To save it before that goes up would change that one instead of making a new one.
 */
internal suspend fun BookmarkDao.isStillTaken(new: BookmarkEntity): Boolean {
    val address = new.url.asServerAddress()
    return getPendingBookmarks(new.accountId).any {
        val isTheSame = it.url.asServerAddress() == address
        val isTheOneItHad = it.serverUrl?.asServerAddress() == address
        when (it.syncStatus) {
            // One whose answer was lost is also there, although its id is not known.
            BookmarksSyncStatus.PENDING_DELETE -> (it.id > 0 || it.sentAt != null) && (isTheSame || isTheOneItHad)
            BookmarksSyncStatus.PENDING_UPDATE ->
                // Its other changes are going up right now, and would fall on top of the new one.
                isTheOneItHad || (isTheSame && InFlightUploads.isInFlight(InFlightUploads.BOOKMARKS, it.id))
            else -> false
        }
    }
}

/**
 * Whether [bookmark] has a tag that has been renamed or deleted here and is still in the server with that name. It has
 * been put after that, so it goes up after that, or it would be renamed or deleted too.
 */
internal suspend fun BookmarkTagDao.isAnyWaiting(bookmark: BookmarkEntity): Boolean {
    val isSent = bookmark.syncStatus == BookmarksSyncStatus.PENDING_CREATE ||
        bookmark.touchedFields()?.contains("tags") ?: true
    if (!isSent || bookmark.tags.isEmpty()) return false
    val waiting = getPendingTags(bookmark.accountId).flatMap { tag ->
        if (tag.syncStatus == BookmarksSyncStatus.PENDING_DELETE) tag.serverNames else tag.serverNames - tag.name
    }.toSet()
    return bookmark.tagList.any { it in waiting }
}
