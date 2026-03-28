package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkTagDao {

    @Query("SELECT * FROM bookmark_tags WHERE accountId = :accountId ORDER BY name ASC")
    fun observeTags(accountId: String): Flow<List<BookmarkTagEntity>>

    @Query("SELECT * FROM bookmark_tags WHERE accountId = :accountId ORDER BY name ASC")
    suspend fun getTags(accountId: String): List<BookmarkTagEntity>

    @Upsert
    suspend fun upsertTags(tags: List<BookmarkTagEntity>)

    @Query("DELETE FROM bookmark_tags WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM bookmark_tags")
    suspend fun deleteAll()
}
