package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/** Ver la nota de política en `DeckDatabaseFactory`. */
fun getBookmarksRoomDatabase(
    builder: RoomDatabase.Builder<BookmarksDatabase>
): BookmarksDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        // Ojo con el orden: `fallbackToDestructiveMigrationOnDowngrade` vuelve a poner
        // `requireMigration = true` y **anula** al `fallbackToDestructiveMigration` de antes, así que
        // encadenarlos deja la base sin red para las SUBIDAS de versión. Y no hace falta: el
        // destructivo general ya cubre también las bajadas.
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
}

expect fun getBookmarksDatabaseBuilder(): RoomDatabase.Builder<BookmarksDatabase>
