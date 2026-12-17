package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.tagList
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest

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
        folders = if (isTouched("folders")) folderIds else null
    )
}

/** What the user has changed in this row with respect to [other], an earlier version of the same one. */
private fun BookmarkEntity.fieldsChangedSince(other: BookmarkEntity): Set<String> = buildSet {
    if (url != other.url) add("url")
    if (title != other.title) add("title")
    if (description != other.description) add("description")
    if (tags != other.tags) add("tags")
    if (folders != other.folders) add("folders")
}

internal fun BookmarkEntity.hasTheSameEditAs(sent: BookmarkEntity): Boolean =
    syncStatus == sent.syncStatus && pendingFields == sent.pendingFields && fieldsChangedSince(sent).isEmpty()

internal fun BookmarkFolderEntity.hasTheSameEditAs(sent: BookmarkFolderEntity): Boolean =
    syncStatus == sent.syncStatus && title == sent.title && parentFolder == sent.parentFolder

/** What the server answered to [sent], with what has been edited in the [row] since then waiting on top. */
internal fun BookmarkEntity.withEditsSince(sent: BookmarkEntity, row: BookmarkEntity): BookmarkEntity {
    val edited = row.fieldsChangedSince(sent)
    if (edited.isEmpty()) return this
    return copy(
        url = if ("url" in edited) row.url else url,
        title = if ("title" in edited) row.title else title,
        description = if ("description" in edited) row.description else description,
        tags = if ("tags" in edited) row.tags else tags,
        folders = if ("folders" in edited) row.folders else folders,
        syncStatus = BookmarksSyncStatus.PENDING_UPDATE,
        pendingFields = edited.joinToString(",")
    )
}
