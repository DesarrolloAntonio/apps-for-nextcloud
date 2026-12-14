package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest

/**
 * The PUT of a bookmark with **everything pending and nothing else**: the fields recorded in
 * `pendingFields`, or the whole row if it comes from an earlier version that did not record them.
 *
 * Both the queue and the online save use it. When the online save sent only the field just edited
 * and counted the row as uploaded, it lost what the queue had not uploaded yet: a title changed
 * offline vanished when the description was edited as soon as the connection came back (measured).
 */
internal fun BookmarkEntity.pendingUpdateRequest(): UpdateBookmarkRequest {
    val touchedFields = pendingFields?.split(",")?.filter { it.isNotBlank() }?.toSet()
    fun isTouched(fieldName: String) = touchedFields == null || fieldName in touchedFields
    return UpdateBookmarkRequest(
        url = if (isTouched("url")) url else null,
        title = if (isTouched("title")) title else null,
        description = if (isTouched("description")) description else null,
        tags = if (isTouched("tags")) (if (tags.isBlank()) emptyList() else tags.split("|")) else null,
        folders = if (isTouched("folders")) {
            if (folders.isBlank()) emptyList() else folders.split("|").mapNotNull { it.toIntOrNull() }
        } else {
            null
        }
    )
}
