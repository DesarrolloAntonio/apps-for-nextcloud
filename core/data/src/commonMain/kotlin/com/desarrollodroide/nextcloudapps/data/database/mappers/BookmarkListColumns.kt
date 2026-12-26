package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus

/*
 * The `tags` and `folders` columns of a bookmark hold a list joined by `|`.
 *
 * `|` is a valid character inside a tag, so it is escaped: otherwise a tag named `a|b` would be read
 * back as two. So is the backslash that escapes it, or a tag named `C:\pics` would be read as `C:|ics`. Nothing should
 * split or join those columns by hand.
 */

private const val SEPARATOR = "|"

internal fun encodeTags(tags: List<String>): String =
    tags.joinToString(SEPARATOR) { it.replace("\\", "\\\\").replace(SEPARATOR, "\\p") }

private val ESCAPED = Regex("""\\[\\p]""")

private fun decodeTag(stored: String): String =
    ESCAPED.replace(stored) { if (it.value == "\\p") SEPARATOR else "\\" }

/**
 * The names the server can know this tag by. After a rename that has not gone up they are the ones it had, and there is
 * more than one if it was given the name of another tag.
 */
internal val BookmarkTagEntity.serverNames: List<String>
    get() {
        val old = pendingOldName?.split(SEPARATOR)?.map(::decodeTag) ?: return listOf(name)
        // The answer to the rename may have been lost, and then the server has it with the new name.
        return if (syncStatus == BookmarksSyncStatus.PENDING_DELETE) (old + name).distinct() else old
    }

internal fun encodeFolderIds(folderIds: List<Int>): String = folderIds.joinToString(SEPARATOR)

internal val BookmarkEntity.tagList: List<String>
    get() = if (tags.isBlank()) emptyList() else tags.split(SEPARATOR).map(::decodeTag)

internal val BookmarkEntity.folderIds: List<Int>
    get() = folders.split(SEPARATOR).mapNotNull { it.toIntOrNull() }
