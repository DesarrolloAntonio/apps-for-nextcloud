package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * La migración 1 → 2 de Notes contra los esquemas exportados (QA17-07-03).
 *
 * Lo que se prueba es que `postAttempted` sale `NOT NULL DEFAULT 1` —si el `ALTER` y la entidad no
 * cuadran, `runMigrationsAndValidate` lo canta— y que una nota que ya estuviera encolada se queda en
 * 1: lo de antes de esta versión sigue pudiendo adoptar su gemela, que es como se comportaba hasta
 * ahora. Sólo lo que se escriba sin red a partir de aquí se marcará con 0.
 */
class NotesMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = NotesDatabase::class,
        file = InstrumentationRegistry.getInstrumentation().targetContext
            .getDatabasePath("notes-migration-test.db"),
        driver = BundledSQLiteDriver()
    )

    /**
     * El helper comparte fichero entre los tests de la clase y el orden no está garantizado: sin
     * borrarlo, `createDatabase(1)` abría el que el otro test había dejado en la 3.
     */
    @Before
    fun borrarFichero() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getDatabasePath("notes-migration-test.db").delete()
    }

    @Test
    fun laNotaYaEncoladaSigueAdoptandoSuGemela() {
        val v1 = helper.createDatabase(version = 1)
        v1.execSQL(
            "INSERT INTO notes (id, title, content, category, favorite, modified, readonly, etag, " +
                "accountId, cachedAt, syncStatus, baseEtag, localModified) " +
                "VALUES (-7, 'QA_MD', 'borrador', '', 0, 0, 0, '', 'cuenta', 0, 'PENDING_CREATE', '', 0)"
        )
        v1.close()

        val v2 = helper.runMigrationsAndValidate(version = 2, migrations = listOf(NOTES_MIGRATION_1_2))

        val fila = v2.prepare("SELECT postAttempted FROM notes WHERE id = -7")
        assertEquals(true, fila.step())
        assertEquals(1, fila.getInt(0))
        fila.close()
        v2.close()
    }

    /**
     * 2 → 3 (QA17-07b-01): `pendingFields` sale NULLABLE y una nota que ya estaba encolada se queda
     * con `null`, que es lo que hace que se suba entera y se resuelva como antes.
     */
    @Test
    fun laNotaYaEncoladaSeQuedaSinCamposApuntados() {
        val v2 = helper.createDatabase(version = 2)
        v2.execSQL(
            "INSERT INTO notes (id, title, content, category, favorite, modified, readonly, etag, " +
                "accountId, cachedAt, syncStatus, baseEtag, localModified, postAttempted) " +
                "VALUES (8, 'QA_MD', 'editada sin red', '', 0, 0, 0, 'e8', 'cuenta', 0, 'PENDING_UPDATE', 'e8', 0, 1)"
        )
        v2.close()

        val v3 = helper.runMigrationsAndValidate(version = 3, migrations = listOf(NOTES_MIGRATION_2_3))

        val fila = v3.prepare("SELECT pendingFields, content FROM notes WHERE id = 8")
        assertEquals(true, fila.step())
        assertEquals(true, fila.isNull(0))
        assertEquals("editada sin red", fila.getText(1))
        fila.close()
        v3.close()
    }
}
