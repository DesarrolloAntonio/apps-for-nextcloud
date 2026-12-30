package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * A builder for the database stored as [fileName], in the place each platform keeps them.
 *
 * @param inBackups `false` for one that must not come back as it was days ago. On Android none of them is backed up.
 */
internal expect inline fun <reified T : RoomDatabase> databaseBuilder(
    fileName: String,
    inBackups: Boolean = true
): RoomDatabase.Builder<T>

/**
 * Opens a database with the migration policy shared by all of them.
 *
 * Every schema change means: bump `version`, write its `Migration`, and add its instrumented test. The
 * `.json` files in `schemas` are exported by the Room plugin, which is what lets a migration be tested
 * with `MigrationTestHelper` instead of by eye.
 *
 * There is no destructive fallback for UPGRADES. If a version bump arrives without its `Migration`,
 * Room throws `IllegalStateException` on the first development launch: it fails loudly on the
 * developer's machine instead of silently wiping the user's database.
 *
 * The only safety net is for DOWNGRADES, which happen when someone installs an older APK over a newer
 * one: the new schema cannot be migrated back. Mind the order if another `fallback` is ever added:
 * `fallbackToDestructiveMigrationOnDowngrade` sets `requireMigration = true` again, so chained AFTER a
 * `fallbackToDestructiveMigration` it cancels it.
 */
internal fun <T : RoomDatabase> RoomDatabase.Builder<T>.open(vararg migrations: Migration): T =
    setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(*migrations)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
