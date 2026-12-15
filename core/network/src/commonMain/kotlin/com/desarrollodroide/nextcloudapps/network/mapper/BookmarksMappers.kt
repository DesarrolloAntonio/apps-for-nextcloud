package com.desarrollodroide.nextcloudapps.network.mapper

import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.*

// Bookmark mappers
fun BookmarkDTO.toDomain(): Bookmark = Bookmark(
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
    tags = tags,
    folders = folders,
    htmlContent = htmlContent,
    textContent = textContent
)

fun CreateBookmarkRequest.toDTO(): CreateBookmarkRequestDTO = CreateBookmarkRequestDTO(
    url = url,
    title = title,
    description = description,
    tags = tags,
    folders = folders
)

fun UpdateBookmarkRequest.toDTO(): UpdateBookmarkRequestDTO = UpdateBookmarkRequestDTO(
    url = url,
    title = title,
    description = description,
    tags = tags,
    folders = folders
)

// Folder mappers
fun FolderDTO.toDomain(): Folder = Folder(
    id = id,
    title = title,
    // Coalesce missing/null `parent_folder` to -1 (root). This happens for
    // trashed folders (`GET /folder/deleted`), which come back with the
    // field absent because the server detached them from their parent
    // during soft-delete.
    parentFolder = parentFolder ?: -1,
    userId = userId,
    userDisplayName = userDisplayName,
    children = children?.map { it.toDomain() }
)

fun CreateFolderRequest.toDTO(): CreateFolderRequestDTO = CreateFolderRequestDTO(
    title = title,
    parentFolder = parentFolder
)

fun UpdateFolderRequest.toDTO(): UpdateFolderRequestDTO = UpdateFolderRequestDTO(
    title = title,
    parentFolder = parentFolder
)

// Tag mappers

fun RenameTagRequest.toDTO(): RenameTagRequestDTO = RenameTagRequestDTO(
    name = name
)

// Share mappers
fun ShareDTO.toDomain(): Share = Share(
    id = id,
    folderId = folderId,
    participant = participant,
    type = type,
    canWrite = canWrite,
    canShare = canShare
)

fun CreateShareRequest.toDTO(): CreateShareRequestDTO = CreateShareRequestDTO(
    participant = participant,
    type = type,
    canWrite = canWrite,
    canShare = canShare
)

fun UpdateShareRequest.toDTO(): UpdateShareRequestDTO = UpdateShareRequestDTO(
    canWrite = canWrite,
    canShare = canShare
)
