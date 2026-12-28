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
 * The 1 → 2 migration of News, which creates the table of articles again to split its single sync state into the read
 * one and the starred one. `runMigrationsAndValidate` compares the result with the exported schema, indices and
 * foreign key included.
 */
class NewsMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = NewsDatabase::class,
        file = InstrumentationRegistry.getInstrumentation().targetContext
            .getDatabasePath("news-migration-test.db"),
        driver = BundledSQLiteDriver()
    )

    /** The one of the last time stays on the device, already migrated. */
    @Before
    fun startWithNothing() {
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase("news-migration-test.db")
    }

    @Test
    fun eachPendingChangeGoesToItsOwnColumn() {
        val v1 = helper.createDatabase(version = 1)
        v1.execSQL(
            "INSERT INTO news_feeds (id, url, title, added, unreadCount, ordering, pinned, updateErrorCount, " +
                "accountId, cachedAt) VALUES (1, 'https://example.com/feed', 'Feed', 0, 0, 0, 0, 0, 'account', 0)"
        )
        // One article for each value of the old column.
        listOf("SYNCED", "PENDING_READ", "PENDING_UNREAD", "PENDING_STAR", "PENDING_UNSTAR")
            .forEachIndexed { index, state ->
                v1.execSQL(
                    "INSERT INTO news_items (id, guid, guidHash, title, feedId, unread, starred, rtl, accountId, " +
                        "cachedAt, syncStatus) VALUES ($index, 'g', 'h', 'Article', 1, 1, 0, 0, 'account', 0, '$state')"
                )
            }
        v1.close()

        val v2 = helper.runMigrationsAndValidate(version = 2, migrations = listOf(NEWS_MIGRATION_1_2))

        val rows = v2.prepare("SELECT readSyncStatus, starSyncStatus FROM news_items ORDER BY id")
        val migrated = buildList { while (rows.step()) add(rows.getText(0) to rows.getText(1)) }
        rows.close()
        v2.close()
        assertEquals(
            listOf(
                "SYNCED" to "SYNCED",
                "PENDING_READ" to "SYNCED",
                "PENDING_UNREAD" to "SYNCED",
                "SYNCED" to "PENDING_STAR",
                "SYNCED" to "PENDING_UNSTAR"
            ),
            migrated
        )
    }
}
