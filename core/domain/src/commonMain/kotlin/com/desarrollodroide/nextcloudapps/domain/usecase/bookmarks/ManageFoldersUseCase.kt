package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class ManageFoldersUseCase(
    private val bookmarksRepository: BookmarksRepository
) {
    suspend fun getFolderHierarchy(
        account: NextcloudAccount,
        root: Int = -1,
        layers: Int? = null
    ): Result<List<Folder>> {
        return bookmarksRepository.getFolderHierarchy(account, root, layers)
    }
    
    fun observeFolders(
        account: NextcloudAccount
    ): Flow<List<Folder>> {
        return bookmarksRepository.observeFolders(account)
    }

    suspend fun createFolder(
        account: NextcloudAccount,
        title: String,
        parentFolder: Int = -1
    ): Result<Folder> {
        // Validate title
        if (title.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.FOLDER_TITLE_EMPTY))
        }
        
        if (title.length > 255) {
            return Result.failure(InvalidInputException(UiMessage.FOLDER_TITLE_TOO_LONG.text(255)))
        }
        
        return bookmarksRepository.createFolder(account, title, parentFolder)
    }
    
    suspend fun updateFolder(
        account: NextcloudAccount,
        folderId: Int,
        title: String? = null,
        parentFolder: Int? = null
    ): Result<Folder> {
        // Validate title if provided
        title?.let {
            if (it.isBlank()) {
                return Result.failure(InvalidInputException(UiMessage.FOLDER_TITLE_EMPTY))
            }
            if (it.length > 255) {
                return Result.failure(InvalidInputException(UiMessage.FOLDER_TITLE_TOO_LONG.text(255)))
            }
        }
        
        // Prevent moving folder to itself
        if (parentFolder == folderId) {
            return Result.failure(InvalidInputException(UiMessage.FOLDER_INTO_ITSELF))
        }
        
        val request = UpdateFolderRequest(
            title = title,
            parentFolder = parentFolder
        )
        
        return bookmarksRepository.updateFolder(account, folderId, request)
    }
    
    suspend fun deleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> {
        // Prevent deleting root folder
        if (folderId == -1) {
            return Result.failure(InvalidInputException(UiMessage.FOLDER_ROOT_NOT_DELETED))
        }

        return bookmarksRepository.deleteFolder(account, folderId)
    }

    /** Restore a folder from trash back to its original parent. */
    suspend fun restoreFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> = bookmarksRepository.restoreFolder(account, folderId)

    /** Permanently delete a folder that is already in trash. Cannot be undone. */
    suspend fun permanentlyDeleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> = bookmarksRepository.permanentlyDeleteFolder(account, folderId)

    suspend fun moveFolder(
        account: NextcloudAccount,
        folderId: Int,
        newParentId: Int
    ): Result<Folder> {
        // Prevent moving root folder
        if (folderId == -1) {
            return Result.failure(InvalidInputException(UiMessage.FOLDER_ROOT_NOT_MOVED))
        }
        
        // Prevent moving folder to itself
        if (folderId == newParentId) {
            return Result.failure(InvalidInputException(UiMessage.FOLDER_INTO_ITSELF))
        }
        
        // Prevent moving a folder into one of its own descendants (would create a cycle in the tree). With the
        // folders of the device, so that it can be done offline; the ones of the server are checked on uploading it.
        val folder = bookmarksRepository.observeFolders(account).first().find(folderId)
        if (folder != null && newParentId in collectFolderIds(folder.children.orEmpty())) {
            return Result.failure(InvalidInputException(UiMessage.FOLDER_INTO_ITS_CHILD))
        }

        return updateFolder(
            account = account,
            folderId = folderId,
            parentFolder = newParentId
        )
    }

    private fun List<Folder>.find(folderId: Int): Folder? =
        firstNotNullOfOrNull { if (it.id == folderId) it else it.children?.find(folderId) }

    /** Collect every folder id in a (possibly nested) folder tree. */
    private fun collectFolderIds(folders: List<Folder>): Set<Int> {
        val ids = mutableSetOf<Int>()
        fun visit(list: List<Folder>) {
            for (folder in list) {
                ids.add(folder.id)
                folder.children?.let { visit(it) }
            }
        }
        visit(folders)
        return ids
    }
    
    /**
     * Fingerprint of a folder's content, to skip the download if nothing has changed.
     *
     * The server hashes only the fields it is asked for: without `description` and `tags`, editing them on
     * the web would not change the fingerprint and the app would keep the old data. It does not support
     * `target` (400 "Unsupported operation"), so these four are the maximum.
     */
    suspend fun getFolderHash(
        account: NextcloudAccount,
        folderId: Int,
        fields: List<String> = listOf("title", "url", "description", "tags")
    ): Result<String> {
        return bookmarksRepository.getFolderHash(account, folderId, fields)
    }

    /**
     * Root-folder hash saved after the last successful FULL sync (change detection), or null. Persisted per
     * account, so reopening an unchanged account can skip the whole /bookmark download.
     */
    suspend fun getPersistedRootHash(account: NextcloudAccount): String? =
        bookmarksRepository.getPersistedRootHash(account)

    /** Persist the root-folder hash after a successful full sync. */
    suspend fun setPersistedRootHash(account: NextcloudAccount, hash: String) =
        bookmarksRepository.setPersistedRootHash(account, hash)
}
