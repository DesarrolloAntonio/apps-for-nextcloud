package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import com.desarrollodroide.nextcloudapps.data.database.converters.BookmarksTypeConverters
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity

@Database(
    entities = [
        BookmarkEntity::class,
        BookmarkFolderEntity::class,
        BookmarkTagEntity::class
    ],
    // 2: `BookmarkEntity.pendingFields` — qué campos se editaron sin red (QA17-07-02), para que el
    // drenaje no pise lo que se haya cambiado desde otro sitio. Migración: `BOOKMARKS_MIGRATION_1_2`.
    version = 2,
    exportSchema = true
)
@ConstructedBy(BookmarksDatabaseConstructor::class)
@TypeConverters(BookmarksTypeConverters::class)
abstract class BookmarksDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun bookmarkFolderDao(): BookmarkFolderDao
    abstract fun bookmarkTagDao(): BookmarkTagDao
}

// The Room compiler generates the `actual` implementations.
@Suppress("KotlinNoActualForExpect")
expect object BookmarksDatabaseConstructor : RoomDatabaseConstructor<BookmarksDatabase> {
    override fun initialize(): BookmarksDatabase
}
