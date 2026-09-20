package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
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
}
