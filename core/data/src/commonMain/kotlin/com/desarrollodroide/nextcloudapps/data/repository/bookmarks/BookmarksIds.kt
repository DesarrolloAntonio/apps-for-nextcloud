package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Whose are the rows of the Bookmarks tables. */
internal val NextcloudAccount.bookmarksId: String
    get() = "$username@$serverUrl"

/** All the tags, for `InFlightUploads`: what is done to one can change another, so they go up one behind another. */
internal const val BOOKMARK_TAGS = "bookmark_tags"
internal const val ALL_TAGS = 0

/** The id a folder has now: the screen may still have the temporary one. */
internal fun UploadedIds.folder(folderId: Int): Int = of(UploadedIds.BOOKMARK_FOLDERS, folderId) ?: folderId

/** The same for a bookmark. */
internal fun UploadedIds.bookmark(bookmarkId: Int): Int = of(UploadedIds.BOOKMARKS, bookmarkId) ?: bookmarkId

/** The time in seconds, as the server gives it. */
@OptIn(ExperimentalTime::class)
internal fun secondsNow(): Long = Clock.System.now().epochSeconds
