package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Migration policy for the four databases.
 *
 * There is no destructive fallback for UPGRADES. If a version bump arrives without its `Migration`,
 * Room throws `IllegalStateException` on the first development launch. It fails loudly on the
 * developer's machine instead of silently on the user's phone. A blanket
 * `fallbackToDestructiveMigration(dropAllTables = true)` would be a permanent permission to wipe the
 * user's database on any later version bump, and to do it silently.
 *
 * - `fallbackToDestructiveMigrationOnDowngrade` is the only safety net left. A DOWNGRADE only
 *   happens if someone installs an older APK over a newer one, and there is no correct alternative
 *   then: the new schema cannot be migrated back.
 *
 * Mind the ORDER of the `fallback` calls. `fallbackToDestructiveMigrationOnDowngrade` sets
 * `requireMigration = true` again, so chained AFTER a `fallbackToDestructiveMigration` it cancels it.
 * It does not matter here because there is no general destructive fallback, but it is an easy trap.
 *
 * Every schema change means: bump `version`, write its `Migration`, and add its instrumented test.
 * The `.json` files in `schemas` are exported (`core/data/build.gradle.kts` →
 * `room { schemaDirectory(...) }`), which is what lets a migration be tested with
 * `MigrationTestHelper` instead of by eye.
 */

/**
 * v1 → v2: adds the `referenceData` column to `cards` (reference cards: the raw title carries the
 * URL and the server resolves the real title).
 *
 * Nullable TEXT without `DEFAULT`: that is exactly what `ADD COLUMN` produces, so the resulting
 * schema matches what Room expects without recreating the table.
 */
val DECK_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `cards` ADD COLUMN `referenceData` TEXT")
    }
}

/**
 * v2 → v3: adds `syncStatus` to `card_label_cross_ref` (adding and removing labels offline).
 *
 * `NOT NULL DEFAULT 'SYNCED'` because everything already in the table came from the server. The
 * quoted literal is exactly what `@ColumnInfo(defaultValue = "SYNCED")` produces, so the migrated
 * schema matches what Room expects.
 */
val DECK_MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "ALTER TABLE `card_label_cross_ref` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED'"
        )
    }
}

/**
 * 3 → 4: `cards.pendingFields`, the list of fields the user edited offline.
 * Nullable on purpose: anything already queued is uploaded as before, in full.
 */
val DECK_MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `cards` ADD COLUMN `pendingFields` TEXT")
    }
}

fun getRoomDatabase(
    builder: RoomDatabase.Builder<DeckDatabase>
): DeckDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(DECK_MIGRATION_1_2, DECK_MIGRATION_2_3, DECK_MIGRATION_3_4)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getDatabaseBuilder(): RoomDatabase.Builder<DeckDatabase>
