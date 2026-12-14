package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * See the policy note in `DeckDatabaseFactory`.
 *
 * Every schema change has to bring its own `Migration`: with no general destructive fallback,
 * bumping the version number alone makes Room fail on startup.
 */
/**
 * 1 → 2: `notes.postAttempted`. Existing rows stay at `1`: anything queued by an earlier version can
 * still adopt its twin, which is how it behaved before.
 */
val NOTES_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `postAttempted` INTEGER NOT NULL DEFAULT 1")
    }
}

/**
 * 2 → 3: `notes.pendingFields`, the fields the user changed and that have not been uploaded yet.
 * Anything already queued stays `NULL` and is uploaded and resolved as before.
 */
val NOTES_MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `pendingFields` TEXT")
    }
}

fun getNotesRoomDatabase(
    builder: RoomDatabase.Builder<NotesDatabase>
): NotesDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(NOTES_MIGRATION_1_2, NOTES_MIGRATION_2_3)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getNotesDatabaseBuilder(): RoomDatabase.Builder<NotesDatabase>
