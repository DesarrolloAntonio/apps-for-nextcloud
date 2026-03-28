package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {

    @Query("SELECT * FROM bookmarks WHERE accountId = :accountId ORDER BY lastmodified DESC")
    fun observeAllBookmarks(accountId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE accountId = :accountId ORDER BY lastmodified DESC")
    suspend fun getAllBookmarks(accountId: String): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE id = :bookmarkId AND accountId = :accountId")
    suspend fun getBookmarkById(bookmarkId: Int, accountId: String): BookmarkEntity?

    @Query("SELECT MAX(lastmodified) FROM bookmarks WHERE accountId = :accountId")
    suspend fun getMaxLastModified(accountId: String): Long?

    @Upsert
    suspend fun upsertBookmarks(bookmarks: List<BookmarkEntity>)

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId AND accountId = :accountId")
    suspend fun deleteBookmark(bookmarkId: Int, accountId: String)

    @Query("DELETE FROM bookmarks WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM bookmarks")
    suspend fun deleteAll()
}
