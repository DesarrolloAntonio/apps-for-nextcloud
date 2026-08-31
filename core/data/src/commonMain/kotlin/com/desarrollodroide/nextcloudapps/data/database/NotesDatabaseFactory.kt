package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Ver la nota de política en `DeckDatabaseFactory`.
 *
 * Notes va en la `version = 1` y nunca se ha publicado otra, así que no hay ninguna `Migration` que
 * escribir todavía. El primer cambio de esquema tendrá que traer la suya: sin destructivo general,
 * subir el número a secas hace que Room falle al arrancar.
 */
fun getNotesRoomDatabase(
    builder: RoomDatabase.Builder<NotesDatabase>
): NotesDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getNotesDatabaseBuilder(): RoomDatabase.Builder<NotesDatabase>
