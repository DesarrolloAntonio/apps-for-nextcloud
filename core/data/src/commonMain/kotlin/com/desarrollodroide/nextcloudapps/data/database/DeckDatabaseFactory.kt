package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Política de migraciones de las cuatro bases (revertida el 2026-08-27, de cara a publicar).
 *
 * Entre 2026-07-29 y hoy las cuatro fábricas llevaban `fallbackToDestructiveMigration(dropAllTables
 * = true)`: mientras la app no estuviera publicada no había ninguna instalación con datos que
 * migrar, así que cualquier cambio de esquema simplemente recreaba la base. Eso deja de ser cierto
 * en la v1.0 — esa línea es un permiso permanente para vaciarle la base al usuario en **cualquier**
 * subida de versión posterior, y encima en silencio.
 *
 * Estado actual:
 * - **No hay ningún destructivo para las SUBIDAS.** Si un bump de versión llega sin su `Migration`,
 *   Room revienta con `IllegalStateException` en el primer arranque de desarrollo. Falla ruidoso y
 *   en tu máquina, en vez de silencioso y en el móvil del usuario.
 * - `fallbackToDestructiveMigrationOnDowngrade` es la única red que queda. Una BAJADA de versión
 *   sólo pasa si alguien instala un APK más viejo encima, y ahí no existe alternativa correcta:
 *   el esquema nuevo no se puede des-migrar.
 *
 * ⚠️ **Ojo con el ORDEN de los `fallback`.** `fallbackToDestructiveMigrationOnDowngrade` vuelve a
 * poner `requireMigration = true`, así que encadenado DESPUÉS de un `fallbackToDestructiveMigration`
 * lo anula. No es un problema aquí porque ya no hay destructivo general, pero es la trampa que hizo
 * falta descubrir dos veces.
 *
 * **A partir de ahora, cada cambio de esquema = subir `version` + escribir su `Migration` + su test
 * instrumentado** (`DATA-46` / `AND-32`). Los `.json` de `schemas` están exportados
 * (`core/data/build.gradle.kts` → `room { schemaDirectory(...) }`), que es lo que permite testear
 * una migración con `MigrationTestHelper` en vez de a ojo.
 */

/**
 * v1 → v2: añade la columna `referenceData` a `cards` (tarjetas-referencia, el título crudo trae la
 * URL y el servidor resuelve el título de verdad).
 *
 * TEXT anulable y sin `DEFAULT`: es exactamente lo que produce `ADD COLUMN`, así que el esquema
 * resultante casa con el que Room espera sin tener que recrear la tabla.
 */
val DECK_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `cards` ADD COLUMN `referenceData` TEXT")
    }
}

/**
 * v2 → v3: añade `syncStatus` a `card_label_cross_ref` (QA-A13-05, poner y quitar etiquetas sin
 * red).
 *
 * `NOT NULL DEFAULT 'SYNCED'` porque todo lo que ya está en la tabla vino del servidor. El literal
 * entrecomillado es exactamente lo que produce `@ColumnInfo(defaultValue = "SYNCED")`, así que el
 * esquema migrado casa con el que Room espera.
 */
val DECK_MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "ALTER TABLE `card_label_cross_ref` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED'"
        )
    }
}

/**
 * 3 → 4: `cards.pendingFields`, la lista de campos que el usuario editó sin red (QA17-07-01).
 * Nullable a propósito: lo que ya estuviera encolado se sube como antes, entero.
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
