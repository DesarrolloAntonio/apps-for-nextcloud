package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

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
        .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3, 4)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getDatabaseBuilder(): RoomDatabase.Builder<DeckDatabase>
