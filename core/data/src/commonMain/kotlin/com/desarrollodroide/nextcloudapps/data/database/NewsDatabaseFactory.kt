package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Ver la nota de política en `DeckDatabaseFactory`.
 *
 * **News va en la versión 2, no en la 1.** Las otras tres bajaron de versión al quitar las
 * migraciones (Deck 8→1, Notes 2→1, Bookmarks 3→1), pero News ya estaba en la 1: dejarla en la 1 con
 * un esquema distinto —`syncStatus` partido en `readSyncStatus`/`starSyncStatus` por `DATA-31`—
 * significa mismo número y contenido cambiado, que es justo lo que Room no puede reconciliar. Si
 * cambias el esquema, **cambia el número**, aunque estés quitando migraciones.
 */
fun getNewsRoomDatabase(
    builder: RoomDatabase.Builder<NewsDatabase>
): NewsDatabase {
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

expect fun getNewsDatabaseBuilder(): RoomDatabase.Builder<NewsDatabase>
