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

fun Bookmark.toDTO(): BookmarkDTO = BookmarkDTO(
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

fun CreateBookmarkRequestDTO.toDomain(): CreateBookmarkRequest = CreateBookmarkRequest(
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

fun UpdateBookmarkRequestDTO.toDomain(): UpdateBookmarkRequest = UpdateBookmarkRequest(
    url = url,
    title = title,
    description = description,
    tags = tags,
    folders = folders
)

fun BookmarkResponseDTO.toDomain(): BookmarkResponse = BookmarkResponse(
    status = status,
    item = item?.toDomain(),
    data = data?.map { it.toDomain() }
)

fun BookmarkResponse.toDTO(): BookmarkResponseDTO = BookmarkResponseDTO(
    status = status,
    item = item?.toDTO(),
    data = data?.map { it.toDTO() }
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

fun Folder.toDTO(): FolderDTO = FolderDTO(
    id = id,
    title = title,
    parentFolder = parentFolder,
    userId = userId,
    userDisplayName = userDisplayName,
    children = children?.map { it.toDTO() }
)

fun FolderWithContentsDTO.toDomain(): FolderWithContents = FolderWithContents(
    type = type,
    id = id,
    title = title,
    url = url,
    userId = userId,
    children = children?.map { it.toDomain() }
)

fun FolderWithContents.toDTO(): FolderWithContentsDTO = FolderWithContentsDTO(
    type = type,
    id = id,
    title = title,
    url = url,
    userId = userId,
    children = children?.map { it.toDTO() }
)

fun CreateFolderRequest.toDTO(): CreateFolderRequestDTO = CreateFolderRequestDTO(
    title = title,
    parentFolder = parentFolder
)

fun CreateFolderRequestDTO.toDomain(): CreateFolderRequest = CreateFolderRequest(
    title = title,
    parentFolder = parentFolder
)

fun UpdateFolderRequest.toDTO(): UpdateFolderRequestDTO = UpdateFolderRequestDTO(
    title = title,
    parentFolder = parentFolder
)

fun UpdateFolderRequestDTO.toDomain(): UpdateFolderRequest = UpdateFolderRequest(
    title = title,
    parentFolder = parentFolder
)

fun FolderResponseDTO.toDomain(): FolderResponse = FolderResponse(
    status = status,
    item = item?.toDomain(),
    data = data?.map { it.toDomain() }
)

fun FolderResponse.toDTO(): FolderResponseDTO = FolderResponseDTO(
    status = status,
    item = item?.toDTO(),
    data = data?.map { it.toDTO() }
)

fun FolderContentsResponseDTO.toDomain(): FolderContentsResponse = FolderContentsResponse(
    status = status,
    data = data.map { it.toDomain() }
)

fun FolderContentsResponse.toDTO(): FolderContentsResponseDTO = FolderContentsResponseDTO(
    status = status,
    data = data.map { it.toDTO() }
)

fun FolderCountResponseDTO.toDomain(): FolderCountResponse = FolderCountResponse(
    status = status,
    item = item
)

fun FolderCountResponse.toDTO(): FolderCountResponseDTO = FolderCountResponseDTO(
    status = status,
    item = item
)

fun FolderChildOrderDTO.toDomain(): FolderChildOrder = FolderChildOrder(
    type = type,
    id = id,
    children = children?.map { it.toDomain() }
)

fun FolderChildOrder.toDTO(): FolderChildOrderDTO = FolderChildOrderDTO(
    type = type,
    id = id,
    children = children?.map { it.toDTO() }
)

fun FolderChildOrderRequestDTO.toDomain(): FolderChildOrderRequest = FolderChildOrderRequest(
    data = data.map { it.toDomain() }
)

fun FolderChildOrderRequest.toDTO(): FolderChildOrderRequestDTO = FolderChildOrderRequestDTO(
    data = data.map { it.toDTO() }
)

fun FolderChildOrderResponseDTO.toDomain(): FolderChildOrderResponse = FolderChildOrderResponse(
    status = status,
    data = data?.map { it.toDomain() }
)

fun FolderChildOrderResponse.toDTO(): FolderChildOrderResponseDTO = FolderChildOrderResponseDTO(
    status = status,
    data = data?.map { it.toDTO() }
)

fun PublicTokenResponseDTO.toDomain(): PublicTokenResponse = PublicTokenResponse(
    status = status,
    item = item
)

fun PublicTokenResponse.toDTO(): PublicTokenResponseDTO = PublicTokenResponseDTO(
    status = status,
    item = item
)

fun FolderHashResponseDTO.toDomain(): FolderHashResponse = FolderHashResponse(
    status = status,
    data = data
)

fun FolderHashResponse.toDTO(): FolderHashResponseDTO = FolderHashResponseDTO(
    status = status,
    data = data
)

// Tag mappers
fun TagDTO.toDomain(): Tag = Tag(
    name = name,
    count = count
)

fun Tag.toDTO(): TagDTO = TagDTO(
    name = name,
    count = count
)

fun RenameTagRequest.toDTO(): RenameTagRequestDTO = RenameTagRequestDTO(
    name = name
)

fun RenameTagRequestDTO.toDomain(): RenameTagRequest = RenameTagRequest(
    name = name
)

fun TagResponseDTO.toDomain(): TagResponse = TagResponse(
    status = status
)

fun TagResponse.toDTO(): TagResponseDTO = TagResponseDTO(
    status = status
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

fun Share.toDTO(): ShareDTO = ShareDTO(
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

fun CreateShareRequestDTO.toDomain(): CreateShareRequest = CreateShareRequest(
    participant = participant,
    type = type,
    canWrite = canWrite,
    canShare = canShare
)

fun UpdateShareRequest.toDTO(): UpdateShareRequestDTO = UpdateShareRequestDTO(
    canWrite = canWrite,
    canShare = canShare
)

fun UpdateShareRequestDTO.toDomain(): UpdateShareRequest = UpdateShareRequest(
    canWrite = canWrite,
    canShare = canShare
)

fun ShareResponseDTO.toDomain(): ShareResponse = ShareResponse(
    status = status,
    item = item?.toDomain(),
    data = data?.map { it.toDomain() }
)

fun ShareResponse.toDTO(): ShareResponseDTO = ShareResponseDTO(
    status = status,
    item = item?.toDTO(),
    data = data?.map { it.toDTO() }
)
