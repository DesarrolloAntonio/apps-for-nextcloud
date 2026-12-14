package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * The 2 → 3 migration of Deck against the exported schemas.
 *
 * What is really tested is that the new column of `card_label_cross_ref` comes out with the same
 * `NOT NULL DEFAULT 'SYNCED'` that Room expects —if the ALTER and the entity do not match,
 * `validateMigration` flags it— and that the rows that were already there stay SYNCED instead of
 * coming out blank.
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
    fun existingLabelStaysSynced() {
        val v2 = helper.createDatabase(version = 2)
        v2.execSQL(
            "INSERT INTO boards (id, title, color, archived, ownerUid, lastModified, shared, deletedAt, " +
                "permissionRead, permissionEdit, permissionManage, permissionShare, settingsNotifyDue, " +
                "settingsCalendar, cachedAt, syncStatus) " +
                "VALUES (1, 'QA', '31CC7C', 0, 'alice', 0, 0, 0, 1, 1, 1, 1, 'assigned', 0, 0, 'SYNCED')"
        )
        v2.execSQL(
            "INSERT INTO stacks (id, title, boardId, deletedAt, lastModified, `order`, syncStatus, cachedAt) " +
                "VALUES (1, 'List', 1, 0, 0, 0, 'SYNCED', 0)"
        )
        v2.execSQL(
            "INSERT INTO cards (id, stackId, title, type, `order`, archived, owner, lastModified, createdAt, " +
                "deletedAt, commentsUnread, commentsCount, attachmentCount, overdue, cachedAt, syncStatus) " +
                "VALUES (10, 1, 'Card', 'plain', 0, 0, 'alice', 0, 0, 0, 0, 0, 0, 0, 0, 'SYNCED')"
        )
        v2.execSQL(
            "INSERT INTO labels (id, boardId, title, color, lastModified, cachedAt, syncStatus) " +
                "VALUES (7, 1, 'Urgente', '31CC7C', 0, 0, 'SYNCED')"
        )
        v2.execSQL("INSERT INTO card_label_cross_ref (cardId, labelId) VALUES (10, 7)")
        v2.close()

        val v3 = helper.runMigrationsAndValidate(version = 3, migrations = listOf(DECK_MIGRATION_2_3))

        val row = v3.prepare("SELECT syncStatus FROM card_label_cross_ref WHERE cardId = 10 AND labelId = 7")
        assertEquals(true, row.step())
        assertEquals("SYNCED", row.getText(0))
        row.close()
        v3.close()
    }

    /**
     * 3 → 4: `cards.pendingFields`. What is tested is that the new column comes out NULLABLE —Room
     * validates it against the exported schema— and that a card that was already queued is left with
     * `null`, which is what makes it upload in full, as before the change.
     */
    @Test
    fun alreadyQueuedCardKeepsNoRecordedFields() {
        // The helper shares a file between the tests of the class: without deleting it, `createDatabase`
        // finds the previous test's database and does not create the tables.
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
                "VALUES (1, 'List', 1, 0, 0, 0, 'SYNCED', 0)"
        )
        v3.execSQL(
            "INSERT INTO cards (id, stackId, title, type, `order`, archived, owner, lastModified, createdAt, " +
                "deletedAt, commentsUnread, commentsCount, attachmentCount, overdue, cachedAt, syncStatus) " +
                "VALUES (10, 1, 'Card', 'plain', 0, 0, 'alice', 0, 0, 0, 0, 0, 0, 0, 0, 'PENDING_UPDATE')"
        )
        v3.close()

        val v4 = helper.runMigrationsAndValidate(version = 4, migrations = listOf(DECK_MIGRATION_3_4))

        val row = v4.prepare("SELECT pendingFields FROM cards WHERE id = 10")
        assertEquals(true, row.step())
        assertEquals(true, row.isNull(0))
        row.close()
        v4.close()
    }
}
