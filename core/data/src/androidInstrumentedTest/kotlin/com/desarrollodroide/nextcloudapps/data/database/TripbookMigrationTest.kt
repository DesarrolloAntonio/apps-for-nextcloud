package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The migrations of Tripbook against the exported schemas. */
class TripbookMigrationTest {

    private val file = InstrumentationRegistry.getInstrumentation().targetContext.getDatabasePath("tripbook-migration-test.db")

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = TripbookDatabase::class,
        file = file,
        driver = BundledSQLiteDriver()
    )

    @Before
    fun deleteFile() {
        file.delete()
    }

    /** What was written without a connection is only in the outbox: it has to go through. */
    @Test
    fun whatWasWaitingToGoUpIsStillThere() {
        val v1 = helper.createDatabase(version = 1)
        v1.execSQL(
            "INSERT INTO tripbook_photo_uploads (accountId, photoId, path, mime, failures) " +
                "VALUES ('me', 'p', 'uploads/p.jpg', 'image/jpeg', 0)"
        )
        v1.close()

        val v2 = helper.runMigrationsAndValidate(version = 2, migrations = listOf(TRIPBOOK_MIGRATION_1_2))

        val row = v2.prepare("SELECT path FROM tripbook_photo_uploads WHERE photoId = 'p'")
        assertEquals(true, row.step())
        assertEquals("uploads/p.jpg", row.getText(0))
        row.close()
        v2.close()
    }

    /** The counter has to go through too: with a new one, the server would take the next changes for old ones. */
    @Test
    fun theDownloadGoesOnFromWhereItWas() {
        val v2 = helper.createDatabase(version = 2)
        v2.execSQL(
            "INSERT INTO tripbook_sync_state (accountId, clientId, nextMutationId, cursor, lastSyncAt) " +
                "VALUES ('me', 'phone', 7, 42, 1000)"
        )
        v2.close()

        val v3 = helper.runMigrationsAndValidate(version = 3, migrations = listOf(TRIPBOOK_MIGRATION_2_3))

        val row = v3.prepare("SELECT clientId, nextMutationId, cursor, purgedVersion FROM tripbook_sync_state")
        assertEquals(true, row.step())
        assertEquals(Triple("phone", 7L, 42L), Triple(row.getText(0), row.getLong(1), row.getLong(2)))
        assertEquals("nobody has said it yet", true, row.isNull(3))
        row.close()
        v3.close()
    }
}
