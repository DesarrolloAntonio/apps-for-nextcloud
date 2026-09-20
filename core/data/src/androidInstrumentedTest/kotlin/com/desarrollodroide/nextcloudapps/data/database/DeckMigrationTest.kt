package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * La migración 2 → 3 de Deck contra los esquemas exportados (QA-A13-05).
 *
 * Lo que se prueba de verdad es que la columna nueva de `card_label_cross_ref` sale con el mismo
 * `NOT NULL DEFAULT 'SYNCED'` que Room espera —si el ALTER y la entidad no cuadran, `validateMigration`
 * lo canta— y que las filas que ya estaban se quedan en SYNCED en vez de salir en blanco.
 */
class DeckMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = DeckDatabase::class,
        file = InstrumentationRegistry.getInstrumentation().targetContext
            .getDatabasePath("deck-migration-test.db"),
        driver = BundledSQLiteDriver()
    )

    @Test
    fun laEtiquetaQueYaEstabaSeQuedaComoSincronizada() {
        val v2 = helper.createDatabase(version = 2)
        v2.execSQL(
            "INSERT INTO boards (id, title, color, archived, ownerUid, lastModified, shared, deletedAt, " +
                "permissionRead, permissionEdit, permissionManage, permissionShare, settingsNotifyDue, " +
                "settingsCalendar, cachedAt, syncStatus) " +
                "VALUES (1, 'QA', '31CC7C', 0, 'alice', 0, 0, 0, 1, 1, 1, 1, 'assigned', 0, 0, 'SYNCED')"
        )
        v2.execSQL(
            "INSERT INTO stacks (id, title, boardId, deletedAt, lastModified, `order`, syncStatus, cachedAt) " +
                "VALUES (1, 'Lista', 1, 0, 0, 0, 'SYNCED', 0)"
        )
        v2.execSQL(
            "INSERT INTO cards (id, stackId, title, type, `order`, archived, owner, lastModified, createdAt, " +
                "deletedAt, commentsUnread, commentsCount, attachmentCount, overdue, cachedAt, syncStatus) " +
                "VALUES (10, 1, 'Tarjeta', 'plain', 0, 0, 'alice', 0, 0, 0, 0, 0, 0, 0, 0, 'SYNCED')"
        )
        v2.execSQL(
            "INSERT INTO labels (id, boardId, title, color, lastModified, cachedAt, syncStatus) " +
                "VALUES (7, 1, 'Urgente', '31CC7C', 0, 0, 'SYNCED')"
        )
        v2.execSQL("INSERT INTO card_label_cross_ref (cardId, labelId) VALUES (10, 7)")
        v2.close()

        val v3 = helper.runMigrationsAndValidate(version = 3, migrations = listOf(DECK_MIGRATION_2_3))

        val fila = v3.prepare("SELECT syncStatus FROM card_label_cross_ref WHERE cardId = 10 AND labelId = 7")
        assertEquals(true, fila.step())
        assertEquals("SYNCED", fila.getText(0))
        fila.close()
        v3.close()
    }

    /**
     * 3 → 4: `cards.pendingFields` (QA17-07-01). Lo que se prueba es que la columna nueva sale
     * NULLABLE —Room lo valida contra el esquema exportado— y que una tarjeta que ya estaba encolada
     * se queda con `null`, que es lo que hace que se suba entera, como antes del cambio.
     */
    @Test
    fun laTarjetaYaEncoladaSeQuedaSinCamposApuntados() {
        // El helper comparte fichero entre tests de la clase: sin borrarlo, `createDatabase` se
        // encuentra la base del test anterior y no crea las tablas.
        InstrumentationRegistry.getInstrumentation().targetContext
            .getDatabasePath("deck-migration-test.db").delete()
        val v3 = helper.createDatabase(version = 3)
        v3.execSQL(
            "INSERT INTO boards (id, title, color, archived, ownerUid, lastModified, shared, deletedAt, " +
                "permissionRead, permissionEdit, permissionManage, permissionShare, settingsNotifyDue, " +
                "settingsCalendar, cachedAt, syncStatus) " +
                "VALUES (1, 'QA', '31CC7C', 0, 'alice', 0, 0, 0, 1, 1, 1, 1, 'assigned', 0, 0, 'SYNCED')"
        )
        v3.execSQL(
            "INSERT INTO stacks (id, title, boardId, deletedAt, lastModified, `order`, syncStatus, cachedAt) " +
                "VALUES (1, 'Lista', 1, 0, 0, 0, 'SYNCED', 0)"
        )
        v3.execSQL(
            "INSERT INTO cards (id, stackId, title, type, `order`, archived, owner, lastModified, createdAt, " +
                "deletedAt, commentsUnread, commentsCount, attachmentCount, overdue, cachedAt, syncStatus) " +
                "VALUES (10, 1, 'Tarjeta', 'plain', 0, 0, 'alice', 0, 0, 0, 0, 0, 0, 0, 0, 'PENDING_UPDATE')"
        )
        v3.close()

        val v4 = helper.runMigrationsAndValidate(version = 4, migrations = listOf(DECK_MIGRATION_3_4))

        val fila = v4.prepare("SELECT pendingFields FROM cards WHERE id = 10")
        assertEquals(true, fila.step())
        assertEquals(true, fila.isNull(0))
        fila.close()
        v4.close()
    }
}
