package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.bookmarks.FolderChildOrder
import com.desarrollodroide.nextcloudapps.model.bookmarks.FolderWithContents
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import kotlinx.coroutines.flow.Flow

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
    
    suspend fun getFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Folder> {
        return bookmarksRepository.getFolder(account, folderId)
    }
    
    suspend fun createFolder(
        account: NextcloudAccount,
        title: String,
        parentFolder: Int = -1
    ): Result<Folder> {
        // Validate title
        if (title.isBlank()) {
            return Result.failure(IllegalArgumentException("Folder title cannot be empty"))
        }
        
        if (title.length > 255) {
            return Result.failure(IllegalArgumentException("Folder title cannot exceed 255 characters"))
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
                return Result.failure(IllegalArgumentException("Folder title cannot be empty"))
            }
            if (it.length > 255) {
                return Result.failure(IllegalArgumentException("Folder title cannot exceed 255 characters"))
            }
        }
        
        // Prevent moving folder to itself
        if (parentFolder == folderId) {
            return Result.failure(IllegalArgumentException("Cannot move folder to itself"))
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
            return Result.failure(IllegalArgumentException("Cannot delete root folder"))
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
    
    suspend fun getFolderContents(
        account: NextcloudAccount,
        folderId: Int,
        layers: Int = 0
    ): Result<List<FolderWithContents>> {
        return bookmarksRepository.getFolderContents(account, folderId, layers)
    }
    
    suspend fun getFolderBookmarkCount(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Int> {
        return bookmarksRepository.getFolderBookmarkCount(account, folderId)
    }
    
    suspend fun getFolderChildOrder(
        account: NextcloudAccount,
        folderId: Int,
        layers: Int = 0
    ): Result<List<FolderChildOrder>> {
        return bookmarksRepository.getFolderChildOrder(account, folderId, layers)
    }
    
    suspend fun setFolderChildOrder(
        account: NextcloudAccount,
        folderId: Int,
        order: List<FolderChildOrder>
    ): Result<Unit> {
        return bookmarksRepository.setFolderChildOrder(account, folderId, order)
    }
    
    suspend fun moveFolder(
        account: NextcloudAccount,
        folderId: Int,
        newParentId: Int
    ): Result<Folder> {
        // Prevent moving root folder
        if (folderId == -1) {
            return Result.failure(IllegalArgumentException("Cannot move root folder"))
        }
        
        // Prevent moving folder to itself
        if (folderId == newParentId) {
            return Result.failure(IllegalArgumentException("Cannot move folder to itself"))
        }
        
        // Prevent moving a folder into one of its own descendants (would create a cycle
        // in the tree). getFolderHierarchy(root = folderId) returns the subtree under
        // folderId, so if newParentId appears anywhere in it the move is illegal. Moving
        // to root (-1) is always allowed (root can't be a descendant), and we skip the
        // network call in that case.
        if (newParentId != -1) {
            val descendants = bookmarksRepository.getFolderHierarchy(account, root = folderId, layers = null)
                .getOrElse { return Result.failure(it) }
            if (newParentId in collectFolderIds(descendants)) {
                return Result.failure(IllegalArgumentException("Cannot move a folder into its own descendant"))
            }
        }

        return updateFolder(
            account = account,
            folderId = folderId,
            parentFolder = newParentId
        )
    }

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
     * Huella del contenido de una carpeta, para saltarse la descarga si no ha cambiado nada.
     *
     * QA-A3-07: los campos por defecto eran sólo `title` y `url`, así que editar la **descripción**
     * o las **etiquetas** desde la web no movía la huella y la app se saltaba la descarga: Room se
     * quedaba con lo viejo hasta que alguien tocara el título (comprobado contra el NAS el
     * 2026-09-12: con `title,url` el hash no cambia; con `description,tags` sí). `target` no lo
     * admite el servidor —400 «Unsupported operation»—, así que estos cuatro son el máximo.
     */
    suspend fun getFolderHash(
        account: NextcloudAccount,
        folderId: Int,
        fields: List<String> = listOf("title", "url", "description", "tags")
    ): Result<String> {
        return bookmarksRepository.getFolderHash(account, folderId, fields)
    }

    /**
     * Root-folder hash saved after the last successful FULL sync (Option A change-detection), or null.
     * Persisted per account, so reopening an unchanged account can skip the whole /bookmark download.
     */
    suspend fun getPersistedRootHash(account: NextcloudAccount): String? =
        bookmarksRepository.getPersistedRootHash(account)

    /** Persist the root-folder hash after a successful full sync. */
    suspend fun setPersistedRootHash(account: NextcloudAccount, hash: String) =
        bookmarksRepository.setPersistedRootHash(account, hash)
}
