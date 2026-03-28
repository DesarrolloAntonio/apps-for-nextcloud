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
    tags = if (tags.isBlank()) emptyList() else tags.split("|"),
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
    tags = tags.joinToString("|"),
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

    // Build children recursively
    fun buildChildren(parentId: Int): List<Folder> {
        return filter { it.parentFolder == parentId }
            .mapNotNull { entity ->
                domainMap[entity.id]?.copy(
                    children = buildChildren(entity.id).ifEmpty { null }
                )
            }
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
