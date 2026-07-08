package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * v5 → v6: add the `pending_clone_ops` bridge table (offline copy-card-to-board, F1).
 * MUST be a real migration — a destructive fallback here would wipe pending offline data.
 */
val MIGRATION_5_6: Migration = object : Migration(5, 6) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `pending_clone_ops` " +
                "(`tempCardId` INTEGER NOT NULL, `sourceCardId` INTEGER NOT NULL, " +
                "`targetBoardId` INTEGER NOT NULL, `targetStackId` INTEGER NOT NULL, " +
                "`restoreDuedate` TEXT, PRIMARY KEY(`tempCardId`))"
        )
    }
}

/**
 * v6 → v7: add the nullable `color` column to `cards` (per-card color, Deck 1.18.0+).
 * Additive TEXT column — existing rows get NULL (no color).
 */
val MIGRATION_6_7: Migration = object : Migration(6, 7) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `cards` ADD COLUMN `color` TEXT")
    }
}

/**
 * v7 → v8: add the nullable `startdate` column to `cards` (Deck 1.18.0+).
 *
 * Not just a feature: the card PUT is a full replace, so without caching `startdate` we cannot
 * send it back and every update silently clears the start date (CARD-PUT-001).
 */
val MIGRATION_7_8: Migration = object : Migration(7, 8) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `cards` ADD COLUMN `startdate` TEXT")
    }
}

fun getRoomDatabase(
    builder: RoomDatabase.Builder<DeckDatabase>
): DeckDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        // Versions 1-4 were throwaway pre-release dev schemas → safe to wipe.
        // No blanket destructive fallback: any future version bump (5→6…) MUST
        // ship a real Migration, or the app fails loud instead of silently
        // wiping offline/pending data.
        .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
        .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3, 4)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getDatabaseBuilder(): RoomDatabase.Builder<DeckDatabase>
