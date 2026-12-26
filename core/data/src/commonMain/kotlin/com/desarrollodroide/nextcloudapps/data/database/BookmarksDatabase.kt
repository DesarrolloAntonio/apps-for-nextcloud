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
    // 2: `BookmarkEntity.pendingFields` — which fields were edited offline, so the drain does not overwrite
    // what was changed elsewhere. Migration: `BOOKMARKS_MIGRATION_1_2`.
    // 3: the same for folders, the address that is being changed, and when each new one went out. Migration:
    // `BOOKMARKS_MIGRATION_2_3`.
    version = 3,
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
