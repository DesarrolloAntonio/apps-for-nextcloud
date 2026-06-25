package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * v1 → v2: add the offline-first `syncStatus` column to the three Bookmarks tables (F3). MUST be a
 * real migration — a destructive fallback would wipe pending offline edits. The DEFAULT 'SYNCED'
 * matches the Room-generated schema exactly so runtime schema validation passes; existing rows
 * become SYNCED.
 */
val BOOKMARKS_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `bookmarks` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED'")
        connection.execSQL("ALTER TABLE `bookmark_folders` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED'")
        connection.execSQL("ALTER TABLE `bookmark_tags` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED'")
    }
}

fun getBookmarksRoomDatabase(
    builder: RoomDatabase.Builder<BookmarksDatabase>
): BookmarksDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        // No destructive fallback on upgrade: the v1→v2 bump ships a real Migration, so pending
        // offline edits survive instead of being silently wiped.
        .addMigrations(BOOKMARKS_MIGRATION_1_2)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getBookmarksDatabaseBuilder(): RoomDatabase.Builder<BookmarksDatabase>
