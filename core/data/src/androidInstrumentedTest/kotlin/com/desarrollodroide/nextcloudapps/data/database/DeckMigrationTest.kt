package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The migrations of Deck against the exported schemas, and what they do with the rows that were already there. */
class DeckMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = DeckDatabase::class,
        file = InstrumentationRegistry.getInstrumentation().targetContext
            .getDatabasePath("deck-migration-test.db"),
        driver = BundledSQLiteDriver()
    )

    /**
     * The helper shares a file between the tests of the class: without deleting it, `createDatabase` finds the
     * previous test's database and does not create the tables.
     */
    @Before
    fun deleteFile() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getDatabasePath("deck-migration-test.db").delete()
    }

    /** Card 10, in a list of a board: the columns that the four versions have in common. */
    private fun SQLiteConnection.insertCard(syncStatus: String) {
        execSQL(
            "INSERT INTO boards (id, title, color, archived, ownerUid, lastModified, shared, deletedAt, " +
                "permissionRead, permissionEdit, permissionManage, permissionShare, settingsNotifyDue, " +
                "settingsCalendar, cachedAt, syncStatus) " +
                "VALUES (1, 'QA', '31CC7C', 0, 'alice', 0, 0, 0, 1, 1, 1, 1, 'assigned', 0, 0, 'SYNCED')"
        )
        execSQL(
            "INSERT INTO stacks (id, title, boardId, deletedAt, lastModified, `order`, syncStatus, cachedAt) " +
                "VALUES (1, 'List', 1, 0, 0, 0, 'SYNCED', 0)"
        )
        execSQL(
            "INSERT INTO cards (id, stackId, title, type, `order`, archived, owner, lastModified, createdAt, " +
                "deletedAt, commentsUnread, commentsCount, attachmentCount, overdue, cachedAt, syncStatus) " +
                "VALUES (10, 1, 'Card', 'plain', 0, 0, 'alice', 0, 0, 0, 0, 0, 0, 0, 0, '$syncStatus')"
        )
    }

    /** 1 → 2: `cards.referenceData`, which an existing card does not have until it is synced again. */
    @Test
    fun existingCardComesOutWithoutReferenceData() {
        val v1 = helper.createDatabase(version = 1)
        v1.insertCard(syncStatus = "SYNCED")
        v1.close()

        val v2 = helper.runMigrationsAndValidate(version = 2, migrations = listOf(DECK_MIGRATION_1_2))

        val row = v2.prepare("SELECT referenceData FROM cards WHERE id = 10")
        assertEquals(true, row.step())
        assertEquals(true, row.isNull(0))
        row.close()
        v2.close()
    }

    /**
     * 2 → 3: the new column of `card_label_cross_ref` comes out with the same `NOT NULL DEFAULT 'SYNCED'` that Room
     * expects —if the ALTER and the entity do not match, the validation flags it— and the rows that were already there
     * stay SYNCED instead of coming out blank.
     */
    @Test
    fun existingLabelStaysSynced() {
        val v2 = helper.createDatabase(version = 2)
        v2.insertCard(syncStatus = "SYNCED")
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
     * 3 → 4: `cards.pendingFields`. What is tested is that the new column comes out NULLABLE —Room validates it
     * against the exported schema— and that an already queued card is left with `null`, which is what makes it
     * upload in full.
     */
    @Test
    fun alreadyQueuedCardKeepsNoRecordedFields() {
        val v3 = helper.createDatabase(version = 3)
        v3.insertCard(syncStatus = "PENDING_UPDATE")
        v3.close()

        val v4 = helper.runMigrationsAndValidate(version = 4, migrations = listOf(DECK_MIGRATION_3_4))

        val row = v4.prepare("SELECT pendingFields FROM cards WHERE id = 10")
        assertEquals(true, row.step())
        assertEquals(true, row.isNull(0))
        row.close()
        v4.close()
    }

    /**
     * 4 → 5: what was queued keeps no record of what was touched, so it goes up in full as before, and a comment edited
     * offline has no text of the server to go back to.
     */
    @Test
    fun whatWasQueuedHasNoRecordOfItsFields() {
        val v4 = helper.createDatabase(version = 4)
        v4.insertCard(syncStatus = "PENDING_UPDATE")
        v4.execSQL("UPDATE boards SET syncStatus = 'PENDING_UPDATE'")
        v4.execSQL("UPDATE stacks SET syncStatus = 'PENDING_UPDATE'")
        v4.execSQL(
            "INSERT INTO comments (id, cardId, message, actorId, actorType, actorDisplayName, creationDateTime, " +
                "cachedAt, syncStatus) VALUES (3, 10, 'Edited', 'alice', 'users', 'Alice', '', 0, 'PENDING_UPDATE')"
        )
        v4.close()

        val v5 = helper.runMigrationsAndValidate(version = 5, migrations = listOf(DECK_MIGRATION_4_5))

        for (query in listOf(
            "SELECT pendingFields, title FROM boards",
            "SELECT pendingFields, title FROM stacks",
            "SELECT serverMessage, message FROM comments"
        )) {
            val row = v5.prepare(query)
            assertEquals(query, true, row.step())
            assertEquals(query, true, row.isNull(0))
            assertEquals(query, false, row.isNull(1))
            row.close()
        }
        v5.close()
    }

    /**
     * 4 → 5: nobody wrote down that a card had been moved, so where a queued one is counts as chosen here. And a copy
     * that was edited before being made is still a copy.
     */
    @Test
    fun aQueuedCardKeepsItsPlaceAndAnEditedCopyIsStillACopy() {
        val v4 = helper.createDatabase(version = 4)
        v4.insertCard(syncStatus = "PENDING_UPDATE")
        v4.execSQL("UPDATE cards SET pendingFields = 'title'")
        v4.execSQL(
            "INSERT INTO cards (id, stackId, title, type, `order`, archived, owner, lastModified, createdAt, " +
                "deletedAt, commentsUnread, commentsCount, attachmentCount, overdue, cachedAt, syncStatus, " +
                "pendingFields) " +
                "VALUES (-5, 1, 'Copy', 'plain', 0, 0, 'alice', 0, 0, 0, 0, 0, 0, 0, 0, 'PENDING_UPDATE', 'done')"
        )
        v4.execSQL(
            "INSERT INTO pending_clone_ops (tempCardId, sourceCardId, targetBoardId, targetStackId) " +
                "VALUES (-5, 10, 1, 1)"
        )
        v4.close()

        val v5 = helper.runMigrationsAndValidate(version = 5, migrations = listOf(DECK_MIGRATION_4_5))

        val rows = v5.prepare("SELECT syncStatus, pendingFields FROM cards ORDER BY id DESC")
        assertEquals(true, rows.step())
        assertEquals("PENDING_UPDATE" to "title,order", rows.getText(0) to rows.getText(1))
        assertEquals(true, rows.step())
        assertEquals("PENDING_CLONE" to "done", rows.getText(0) to rows.getText(1))
        rows.close()
        v5.close()
    }

    private fun SQLiteConnection.insertAttachment(id: Int, cardId: Int, type: String, name: String) = execSQL(
        "INSERT INTO attachments (id, cardId, type, data, lastModified, createdAt, createdBy, deletedAt, " +
            "extendedDataFilesize) VALUES ($id, $cardId, '$type', '$name', 1, 2, 'alice', 0, 30)"
    )

    private fun SQLiteConnection.attachments(): List<String> = prepare(
        "SELECT cardId, id, type, data, lastModified, createdAt, createdBy, extendedDataFilesize FROM attachments " +
            "ORDER BY cardId, id, type"
    ).use { row -> buildList { while (row.step()) add((0..7).joinToString(" ") { row.getText(it) }) } }

    /**
     * 5 → 6: the files that were here stay, and from now on two of them can have the same number. The card that had
     * lost one is left without any, which is what makes the board ask for them again.
     */
    @Test
    fun theFilesOfACardStayAndTwoCanHaveTheSameNumber() {
        val v5 = helper.createDatabase(version = 5)
        v5.insertCard(syncStatus = "PENDING_UPDATE")
        v5.execSQL("UPDATE cards SET attachmentCount = 2")
        v5.execSQL(
            "INSERT INTO cards (id, stackId, title, type, `order`, archived, owner, lastModified, createdAt, " +
                "deletedAt, commentsUnread, commentsCount, attachmentCount, overdue, cachedAt, syncStatus) " +
                "VALUES (11, 1, 'It lost one', 'plain', 1, 0, 'alice', 0, 0, 0, 0, 0, 2, 0, 0, 'SYNCED')"
        )
        v5.insertAttachment(id = 5, cardId = 10, type = "file", name = "cover.png")
        v5.insertAttachment(id = 6, cardId = 10, type = "deck_file", name = "list.txt")
        v5.insertAttachment(id = 7, cardId = 11, type = "file", name = "left.png")
        v5.close()

        val v6 = helper.runMigrationsAndValidate(version = 6, migrations = listOf(DECK_MIGRATION_5_6))

        val kept = listOf("10 5 file cover.png 1 2 alice 30", "10 6 deck_file list.txt 1 2 alice 30")
        assertEquals(kept, v6.attachments())
        v6.insertAttachment(id = 5, cardId = 10, type = "deck_file", name = "new.png")
        assertEquals(listOf("10 5 deck_file new.png 1 2 alice 30") + kept, v6.attachments())
        v6.prepare("SELECT syncStatus FROM cards ORDER BY id").use { row ->
            assertEquals(true, row.step())
            assertEquals("PENDING_UPDATE", row.getText(0))
        }
        v6.close()
    }
}
