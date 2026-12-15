package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity

/*
 * The `tags` and `folders` columns of a bookmark hold a list joined by `|`.
 *
 * `|` is a valid character inside a tag, so it is escaped: otherwise a tag named `a|b` would be read
 * back as two. Nothing should split or join those columns by hand.
 */

private const val SEPARATOR = "|"
private const val ESCAPED_SEPARATOR = "\\p"

internal fun encodeTags(tags: List<String>): String =
    tags.joinToString(SEPARATOR) { it.replace(SEPARATOR, ESCAPED_SEPARATOR) }

internal fun encodeFolderIds(folderIds: List<Int>): String = folderIds.joinToString(SEPARATOR)

internal val BookmarkEntity.tagList: List<String>
    get() = if (tags.isBlank()) {
        emptyList()
    } else {
        tags.split(SEPARATOR).map { it.replace(ESCAPED_SEPARATOR, SEPARATOR) }
    }

internal val BookmarkEntity.folderIds: List<Int>
    get() = folders.split(SEPARATOR).mapNotNull { it.toIntOrNull() }
