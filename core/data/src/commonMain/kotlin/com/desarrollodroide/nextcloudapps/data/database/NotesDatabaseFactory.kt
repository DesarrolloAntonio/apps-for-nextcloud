package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * v1 → v2: add the offline-first columns to `notes` (F2). MUST be a real migration — a destructive
 * fallback here would wipe pending offline edits. Defaults match the Room-generated schema exactly
 * (`syncStatus`='SYNCED', `baseEtag`='', `localModified`=0, conflict columns nullable) so Room's
 * runtime schema validation passes. Existing rows seed `baseEtag` from their confirmed `etag`.
 */
val NOTES_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED'")
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `baseEtag` TEXT NOT NULL DEFAULT ''")
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `localModified` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `conflictRemoteContent` TEXT")
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `conflictRemoteEtag` TEXT")
        connection.execSQL("UPDATE `notes` SET `baseEtag` = `etag`")
    }
}

fun getNotesRoomDatabase(
    builder: RoomDatabase.Builder<NotesDatabase>
): NotesDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        // No destructive fallback on upgrade: the v1→v2 bump ships a real Migration, so pending
        // offline edits survive instead of being silently wiped.
        .addMigrations(NOTES_MIGRATION_1_2)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getNotesDatabaseBuilder(): RoomDatabase.Builder<NotesDatabase>
