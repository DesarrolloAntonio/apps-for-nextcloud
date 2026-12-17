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
 * The 1 → 2 migration of Notes against the exported schemas.
 *
 * What is tested is that `postAttempted` comes out `NOT NULL DEFAULT 1` —if the `ALTER` and the
 * entity do not match, `runMigrationsAndValidate` flags it— and that a note that was already
 * queued stays at 1, so it can still adopt its twin. Only what is written offline after the migration is
 * marked with 0.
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
     * The helper shares a file between the tests of the class and the order is not guaranteed: without deleting
     * it, `createDatabase(1)` would open the one another test leaves at version 3.
     */
    @Before
    fun deleteFile() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getDatabasePath("notes-migration-test.db").delete()
    }

    @Test
    fun alreadyQueuedNoteCanStillAdoptItsTwin() {
        val v1 = helper.createDatabase(version = 1)
        v1.execSQL(
            "INSERT INTO notes (id, title, content, category, favorite, modified, readonly, etag, " +
                "accountId, cachedAt, syncStatus, baseEtag, localModified) " +
                "VALUES (-7, 'QA_MD', 'draft', '', 0, 0, 0, '', 'account', 0, 'PENDING_CREATE', '', 0)"
        )
        v1.close()

        val v2 = helper.runMigrationsAndValidate(version = 2, migrations = listOf(NOTES_MIGRATION_1_2))

        val row = v2.prepare("SELECT postAttempted FROM notes WHERE id = -7")
        assertEquals(true, row.step())
        assertEquals(1, row.getInt(0))
        row.close()
        v2.close()
    }

    /**
     * 2 → 3: `pendingFields` comes out NULLABLE and an already queued note is left with `null`, which is what
     * makes it upload in full.
     */
    @Test
    fun alreadyQueuedNoteKeepsNoRecordedFields() {
        val v2 = helper.createDatabase(version = 2)
        v2.execSQL(
            "INSERT INTO notes (id, title, content, category, favorite, modified, readonly, etag, " +
                "accountId, cachedAt, syncStatus, baseEtag, localModified, postAttempted) " +
                "VALUES (8, 'QA_MD', 'edited offline', '', 0, 0, 0, 'e8', 'account', 0, 'PENDING_UPDATE', 'e8', 0, 1)"
        )
        v2.close()

        val v3 = helper.runMigrationsAndValidate(version = 3, migrations = listOf(NOTES_MIGRATION_2_3))

        val row = v3.prepare("SELECT pendingFields, content FROM notes WHERE id = 8")
        assertEquals(true, row.step())
        assertEquals(true, row.isNull(0))
        assertEquals("edited offline", row.getText(1))
        row.close()
        v3.close()
    }

    /** 3 → 4: `sentContent` comes out NULLABLE, and the text of a queued note is still there. */
    @Test
    fun alreadyQueuedNoteDoesNotKnowWhatWentOut() {
        val v3 = helper.createDatabase(version = 3)
        v3.execSQL(
            "INSERT INTO notes (id, title, content, category, favorite, modified, readonly, etag, " +
                "accountId, cachedAt, syncStatus, baseEtag, localModified, postAttempted) " +
                "VALUES (-8, 'QA_MD', 'draft', '', 0, 0, 0, '', 'account', 0, 'PENDING_CREATE', '', 0, 1)"
        )
        v3.close()

        val v4 = helper.runMigrationsAndValidate(version = 4, migrations = listOf(NOTES_MIGRATION_3_4))

        val row = v4.prepare("SELECT sentContent, content FROM notes WHERE id = -8")
        assertEquals(true, row.step())
        assertEquals(true, row.isNull(0))
        assertEquals("draft", row.getText(1))
        row.close()
        v4.close()
    }
}
