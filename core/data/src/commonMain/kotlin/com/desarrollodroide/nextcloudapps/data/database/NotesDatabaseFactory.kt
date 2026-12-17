package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.coroutines.IO

/**
 * 1 → 2: `notes.postAttempted`. Existing rows stay at `1`: it is not known whether their POST went out,
 * so they can still adopt their twin.
 */
val NOTES_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `postAttempted` INTEGER NOT NULL DEFAULT 1")
    }
}

/**
 * 2 → 3: `notes.pendingFields`, the fields the user changed and that have not been uploaded yet.
 * Nullable: rows already queued have no record of what was edited and are uploaded in full.
 */
val NOTES_MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `pendingFields` TEXT")
    }
}

/** 3 → 4: `notes.sentContent`. Nullable: what went out with the POST of the rows already queued is not known. */
val NOTES_MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `sentContent` TEXT")
    }
}

fun openNotesDatabase(): NotesDatabase = databaseBuilder<NotesDatabase>("notes_database.db")
    .open(NOTES_MIGRATION_1_2, NOTES_MIGRATION_2_3, NOTES_MIGRATION_3_4)
