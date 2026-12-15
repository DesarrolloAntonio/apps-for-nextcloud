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

fun openBookmarksDatabase(): BookmarksDatabase =
    databaseBuilder<BookmarksDatabase>("bookmarks_database.db").open(BOOKMARKS_MIGRATION_1_2)
