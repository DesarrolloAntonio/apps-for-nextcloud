package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Ver la nota de política en `DeckDatabaseFactory`: cada cambio de esquema, su `Migration`.
 */

/**
 * 1 → 2: `bookmarks.pendingFields`, la lista de campos editados sin red (QA17-07-02).
 * Nullable a propósito: lo que ya estuviera encolado se manda entero, como antes.
 */
val BOOKMARKS_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `bookmarks` ADD COLUMN `pendingFields` TEXT")
    }
}

fun getBookmarksRoomDatabase(
    builder: RoomDatabase.Builder<BookmarksDatabase>
): BookmarksDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(BOOKMARKS_MIGRATION_1_2)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getBookmarksDatabaseBuilder(): RoomDatabase.Builder<BookmarksDatabase>
