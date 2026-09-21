package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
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
/**
 * 1 → 2: `notes.postAttempted` (QA17-07-03). Las filas que ya existan se quedan en `1`: lo encolado
 * por una versión anterior sigue pudiendo adoptar su gemela, que es como se comportaba hasta ahora.
 */
val NOTES_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `notes` ADD COLUMN `postAttempted` INTEGER NOT NULL DEFAULT 1")
    }
}

/**
 * 2 → 3: `notes.pendingFields` (QA17-07b-01), los campos que el usuario cambió y aún no han subido.
 * Lo que ya estuviera encolado se queda con `NULL` y se sube y resuelve como antes.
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
