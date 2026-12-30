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
 * The migrations of Bookmarks against the exported schemas.
 *
 * What is tested is that each new `pendingFields` column comes out NULLABLE —if the `ALTER` and the entity do
 * not match, `runMigrationsAndValidate` flags it— and that what was already queued is left with `null`,
 * which is what makes it be sent in full on drain.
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

    @Before
    fun forgetTheOneOfTheOtherTest() {
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase("bookmarks-migration-test.db")
    }

    @Test
    fun alreadyQueuedBookmarkKeepsNoRecordedFields() {
        val v1 = helper.createDatabase(version = 1)
        v1.execSQL(
            "INSERT INTO bookmarks (id, url, title, description, added, clickcount, available, " +
                "tags, folders, accountId, cachedAt, syncStatus) " +
                "VALUES (5, 'https://qa.example.invalid/1', 'QA_One', '', 0, 0, 1, '', '', 'account', 0, " +
                "'PENDING_UPDATE')"
        )
        v1.close()

        val v2 = helper.runMigrationsAndValidate(version = 2, migrations = listOf(BOOKMARKS_MIGRATION_1_2))

        val row = v2.prepare("SELECT pendingFields FROM bookmarks WHERE id = 5")
        assertEquals(true, row.step())
        assertEquals(true, row.isNull(0))
        row.close()
        v2.close()
    }

    @Test
    fun alreadyQueuedFolderKeepsNoRecordedFields() {
        val v2 = helper.createDatabase(version = 2)
        v2.execSQL(
            "INSERT INTO bookmark_folders (id, title, parentFolder, accountId, cachedAt, syncStatus) " +
                "VALUES (5, 'QA_Folder', -1, 'account', 0, 'PENDING_UPDATE')"
        )
        v2.execSQL(
            "INSERT INTO bookmark_tags (name, accountId, cachedAt, syncStatus, pendingOldName) " +
                "VALUES ('new', 'account', 0, 'PENDING_UPDATE', 'C:\\a|b')"
        )
        v2.close()

        val v3 = helper.runMigrationsAndValidate(version = 3, migrations = listOf(BOOKMARKS_MIGRATION_2_3))

        val row = v3.prepare("SELECT title, pendingFields FROM bookmark_folders WHERE id = 5")
        assertEquals(true, row.step())
        assertEquals("QA_Folder", row.getText(0))
        assertEquals(true, row.isNull(1))
        row.close()
        // It is a list now, and what separates the names is written another way inside one.
        val tag = v3.prepare("SELECT pendingOldName FROM bookmark_tags")
        assertEquals(true, tag.step())
        assertEquals("C:\\\\a\\pb", tag.getText(0))
        tag.close()
        v3.close()
    }
}
