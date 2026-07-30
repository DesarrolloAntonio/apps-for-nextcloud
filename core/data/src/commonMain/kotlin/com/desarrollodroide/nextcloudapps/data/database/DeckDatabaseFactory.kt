package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Sin migraciones mientras la app no se publique (decisión del usuario, 2026-07-29).
 *
 * Una `Migration` sólo se ejecuta si el móvil ya tiene un fichero de base con una versión menor.
 * La app **nunca ha salido a producción**, así que no existe ese fichero en ningún sitio: cada
 * instalación crea la base directamente en la versión declarada. Las seis migraciones que había
 * escritas a mano (Deck 5→6, 6→7, 7→8; Notes 1→2; Bookmarks 1→2, 2→3) eran **código inalcanzable**,
 * y testearlas (`DATA-46`) habría sido trabajo sobre algo que nunca iba a correr.
 *
 * Así que las cuatro bases vuelven a `version = 1` y durante el desarrollo cualquier cambio de
 * esquema simplemente **recrea la base**: son caché, se rebajan del servidor, y lo único que se
 * pierde son los cambios locales pendientes del móvil de desarrollo.
 *
 * ⚠️ **Al preparar la publicación hay que quitar el `fallbackToDestructiveMigration`** de las cuatro
 * fábricas. A partir de la v1.0 sí hay usuarios con ficheros en disco, y esa línea es un permiso
 * permanente para vaciarles la base en cualquier subida de versión posterior. Desde ahí, cada bump
 * con su `Migration` y su test instrumentado (`DATA-46` / `AND-32`).
 */
fun getRoomDatabase(
    builder: RoomDatabase.Builder<DeckDatabase>
): DeckDatabase {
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

expect fun getDatabaseBuilder(): RoomDatabase.Builder<DeckDatabase>
