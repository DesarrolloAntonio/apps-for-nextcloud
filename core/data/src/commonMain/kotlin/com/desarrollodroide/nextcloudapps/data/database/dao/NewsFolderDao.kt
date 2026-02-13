package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NewsFolderDao {

    @Query("SELECT * FROM news_folders WHERE accountId = :accountId ORDER BY name ASC")
    fun observeFolders(accountId: String): Flow<List<NewsFolderEntity>>

    @Query("SELECT * FROM news_folders WHERE accountId = :accountId")
    suspend fun getFolders(accountId: String): List<NewsFolderEntity>

    @Upsert
    suspend fun upsertFolders(folders: List<NewsFolderEntity>)

    @Query("DELETE FROM news_folders WHERE accountId = :accountId AND id NOT IN (:serverIds)")
    suspend fun deleteRemovedFolders(accountId: String, serverIds: List<Long>)

    @Query("DELETE FROM news_folders WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM news_folders")
    suspend fun deleteAll()
}
