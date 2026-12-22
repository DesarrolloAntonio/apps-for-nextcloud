package com.desarrollodroide.nextcloudapps.domain.repository.bookmarks

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

/** The tags of the bookmarks. */
interface BookmarkTagsRepository {
    suspend fun getTags(
        account: NextcloudAccount
    ): Result<List<String>>
    

    suspend fun deleteTag(
        account: NextcloudAccount,
        tag: String
    ): Result<Unit>
    

    suspend fun renameTag(
        account: NextcloudAccount,
        oldTag: String,
        newTag: String
    ): Result<Unit>
    

    fun observeTags(
        account: NextcloudAccount
    ): Flow<List<String>>

    // Search operations

    // Offline cache operations
}
