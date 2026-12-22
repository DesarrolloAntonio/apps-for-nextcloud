package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount

/** Whose are the rows of the Bookmarks tables. */
internal val NextcloudAccount.bookmarksId: String
    get() = "$username@$serverUrl"

/** The id a folder has now: the screen may still have the temporary one. */
internal fun UploadedIds.folder(folderId: Int): Int = of(UploadedIds.BOOKMARK_FOLDERS, folderId) ?: folderId

/** The same for a bookmark. */
internal fun UploadedIds.bookmark(bookmarkId: Int): Int = of(UploadedIds.BOOKMARKS, bookmarkId) ?: bookmarkId
