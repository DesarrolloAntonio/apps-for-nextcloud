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

/**
 * v2 → v3: offline-first tag rename (F3.3). A tag is keyed by its `name`, so a rename queued offline
 * needs somewhere to remember the ORIGINAL server name to push `renameTag(oldName, newName)` later.
 * Nullable, no DEFAULT (matches the Room-generated schema for `pendingOldName: String? = null`);
 * existing rows get NULL (no pending rename). Delete reuses the existing PENDING_DELETE status, so
 * no extra column is needed for it.
 */
val BOOKMARKS_MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `bookmark_tags` ADD COLUMN `pendingOldName` TEXT")
    }
}

fun getBookmarksRoomDatabase(
    builder: RoomDatabase.Builder<BookmarksDatabase>
): BookmarksDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        // No destructive fallback on upgrade: every bump ships a real Migration, so pending
        // offline edits survive instead of being silently wiped.
        .addMigrations(BOOKMARKS_MIGRATION_1_2, BOOKMARKS_MIGRATION_2_3)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getBookmarksDatabaseBuilder(): RoomDatabase.Builder<BookmarksDatabase>
