package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * La migración 1 → 2 de Bookmarks contra los esquemas exportados (QA17-07-02).
 *
 * Lo que se prueba es que la columna nueva `pendingFields` sale NULLABLE —si el `ALTER` y la entidad
 * no cuadran, `runMigrationsAndValidate` lo canta— y que un marcador que ya estaba encolado se queda
 * con `null`, que es lo que hace que se mande entero al drenar, como antes del cambio.
 */
class BookmarksMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = BookmarksDatabase::class,
        file = InstrumentationRegistry.getInstrumentation().targetContext
            .getDatabasePath("bookmarks-migration-test.db"),
        driver = BundledSQLiteDriver()
    )

    @Test
    fun elMarcadorYaEncoladoSeQuedaSinCamposApuntados() {
        val v1 = helper.createDatabase(version = 1)
        v1.execSQL(
            "INSERT INTO bookmarks (id, url, title, description, added, clickcount, available, " +
                "tags, folders, accountId, cachedAt, syncStatus) " +
                "VALUES (5, 'https://qa.example.invalid/1', 'QA_One', '', 0, 0, 1, '', '', 'cuenta', 0, " +
                "'PENDING_UPDATE')"
        )
        v1.close()

        val v2 = helper.runMigrationsAndValidate(version = 2, migrations = listOf(BOOKMARKS_MIGRATION_1_2))

        val fila = v2.prepare("SELECT pendingFields FROM bookmarks WHERE id = 5")
        assertEquals(true, fila.step())
        assertEquals(true, fila.isNull(0))
        fila.close()
        v2.close()
    }
}
