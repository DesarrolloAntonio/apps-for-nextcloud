package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkFolderDao {

    @Query("SELECT * FROM bookmark_folders WHERE accountId = :accountId ORDER BY title ASC")
    fun observeFolders(accountId: String): Flow<List<BookmarkFolderEntity>>

    @Query("SELECT * FROM bookmark_folders WHERE accountId = :accountId ORDER BY title ASC")
    suspend fun getFolders(accountId: String): List<BookmarkFolderEntity>

    @Upsert
    suspend fun upsertFolders(folders: List<BookmarkFolderEntity>)

    @Query("DELETE FROM bookmark_folders WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM bookmark_folders")
    suspend fun deleteAll()
}
