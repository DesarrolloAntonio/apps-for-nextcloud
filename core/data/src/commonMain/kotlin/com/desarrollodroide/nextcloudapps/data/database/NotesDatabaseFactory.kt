package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

fun getNotesRoomDatabase(
    builder: RoomDatabase.Builder<NotesDatabase>
): NotesDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        // No destructive fallback on upgrade: the first schema bump (v1→v2,
        // e.g. adding syncStatus) MUST ship a real Migration, or the app fails
        // loud instead of silently wiping local data.
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getNotesDatabaseBuilder(): RoomDatabase.Builder<NotesDatabase>
