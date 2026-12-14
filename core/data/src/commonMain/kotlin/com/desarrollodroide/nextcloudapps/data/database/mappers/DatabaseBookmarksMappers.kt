package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

// === Entity -> Domain ===

fun BookmarkEntity.toDomain(): Bookmark = Bookmark(
    id = id,
    url = url,
    target = target,
    title = title,
    description = description,
    added = added,
    lastmodified = lastmodified,
    clickcount = clickcount,
    available = available,
    archivedFile = archivedFile,
    userId = userId,
    // Tags are stored separated by `|`, which is a valid character inside a tag. A tag named `a|b`
    // was read as two, `a` and `b`; and when saved again, the user ended up with two tags where
    // there was one. It is escaped when writing (see `toEntity`) and unescaped here. Old unescaped
    // data is still read the same way.
    tags = if (tags.isBlank()) emptyList() else tags.split("|").map { it.replace("\\p", "|") },
    folders = if (folders.isBlank()) emptyList() else folders.split("|").mapNotNull { it.toIntOrNull() },
    htmlContent = htmlContent,
    textContent = textContent
)

fun BookmarkFolderEntity.toDomain(): Folder = Folder(
    id = id,
    title = title,
    parentFolder = parentFolder,
    userId = userId,
    children = null // Rebuilt from hierarchy
)

// === Domain -> Entity ===

@OptIn(ExperimentalTime::class)
fun Bookmark.toEntity(accountId: String): BookmarkEntity = BookmarkEntity(
    id = id,
    url = url,
    target = target,
    title = title,
    description = description,
    added = added,
    lastmodified = lastmodified,
    clickcount = clickcount,
    available = available,
    archivedFile = archivedFile,
    userId = userId,
    // See `toDomain`. A `|` inside the tag is escaped so it does not split in two.
    tags = tags.joinToString("|") { it.replace("|", "\\p") },
    folders = folders.joinToString("|"),
    htmlContent = htmlContent,
    textContent = textContent,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds()
)

@OptIn(ExperimentalTime::class)
fun Folder.toEntity(accountId: String): BookmarkFolderEntity = BookmarkFolderEntity(
    id = id,
    title = title,
    parentFolder = parentFolder,
    userId = userId,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds()
)

@OptIn(ExperimentalTime::class)
fun String.toBookmarkTagEntity(accountId: String): BookmarkTagEntity = BookmarkTagEntity(
    name = this,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds()
)

// === Hierarchy builder ===

/**
 * Rebuilds folder hierarchy from flat list using parentFolder references.
 * Root folders have parentFolder = -1.
 */
fun List<BookmarkFolderEntity>.buildHierarchy(): List<Folder> {
    val entityMap = associateBy { it.id }
    val domainMap = mutableMapOf<Int, Folder>()

    // First pass: create all folders without children
    forEach { entity ->
        domainMap[entity.id] = entity.toDomain()
    }

    // Second pass: assign children
    val rootFolders = mutableListOf<Folder>()
    forEach { entity ->
        val folder = domainMap[entity.id] ?: return@forEach
        if (entity.parentFolder == -1) {
            rootFolders.add(folder)
        }
    }

    // The recursion had no brake.
    //
    // If two folders point at each other as parent —a cycle—, this went down forever until the stack
    // blew and **killed the app**, with no way out: the cycle is in the database, so it happens again
    // on every launch. No malicious server is needed: receiving a half-applied folder move, or two
    // clients moving folders at the same time, is enough. `visiting` breaks the cycle and leaves the
    // branch out, instead of taking the app down.
    val visiting = mutableSetOf<Int>()
    fun buildChildren(parentId: Int): List<Folder> {
        if (!visiting.add(parentId)) return emptyList()
        val children = filter { it.parentFolder == parentId }
            .mapNotNull { entity ->
                domainMap[entity.id]?.copy(
                    children = buildChildren(entity.id).ifEmpty { null }
                )
            }
        visiting.remove(parentId)
        return children
    }

    return rootFolders.map { folder ->
        folder.copy(children = buildChildren(folder.id).ifEmpty { null })
    }
}

/**
 * Flattens a folder hierarchy (with children) into a flat list of entities.
 */
fun List<Folder>.flattenToEntities(accountId: String): List<BookmarkFolderEntity> {
    val result = mutableListOf<BookmarkFolderEntity>()

    fun flatten(folders: List<Folder>) {
        folders.forEach { folder ->
            result.add(folder.toEntity(accountId))
            folder.children?.let { flatten(it) }
        }
    }

    flatten(this)
    return result
}
