package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.coroutines.IO

/**
 * 1 → 2: `bookmarks.pendingFields`, the list of fields edited offline.
 * Nullable: rows already queued have no record of what was edited and are sent in full.
 */
val BOOKMARKS_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `bookmarks` ADD COLUMN `pendingFields` TEXT")
    }
}

/**
 * 2 → 3: `bookmark_folders.pendingFields`, for the same as in the bookmarks, and what it takes to know what the server
 * has of what has not gone up. The old name of a tag becomes a list of names, written as the ones of a bookmark.
 */
val BOOKMARKS_MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `bookmark_folders` ADD COLUMN `pendingFields` TEXT")
        connection.execSQL("ALTER TABLE `bookmark_folders` ADD COLUMN `sentAfter` INTEGER")
        connection.execSQL("ALTER TABLE `bookmarks` ADD COLUMN `serverUrl` TEXT")
        connection.execSQL("ALTER TABLE `bookmarks` ADD COLUMN `sentAt` INTEGER")
        connection.execSQL(
            "UPDATE `bookmark_tags` SET `pendingOldName` = " +
                "REPLACE(REPLACE(`pendingOldName`, '\\', '\\\\'), '|', '\\p') WHERE `pendingOldName` IS NOT NULL"
        )
    }
}

fun openBookmarksDatabase(): BookmarksDatabase =
    databaseBuilder<BookmarksDatabase>("bookmarks_database.db").open(
        BOOKMARKS_MIGRATION_1_2,
        BOOKMARKS_MIGRATION_2_3
    )
