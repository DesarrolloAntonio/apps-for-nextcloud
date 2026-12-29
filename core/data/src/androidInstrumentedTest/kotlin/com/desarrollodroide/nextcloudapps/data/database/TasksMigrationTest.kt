package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The 1 → 2 migration of the tasks against the exported schemas.
 *
 * A column that does not say the same as the file of its task is a change of the user, and it goes to the server. So
 * what is new in the columns has to come out of the files, and nothing of what was waiting to go up can be lost.
 */
class TasksMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = TasksDatabase::class,
        file = InstrumentationRegistry.getInstrumentation().targetContext.getDatabasePath(FILE),
        driver = BundledSQLiteDriver()
    )

    @Before
    fun deleteFile() {
        InstrumentationRegistry.getInstrumentation().targetContext.getDatabasePath(FILE).delete()
    }

    private fun file(lines: String) =
        "BEGIN:VCALENDAR\r\nBEGIN:VTODO\r\nUID:1\r\nSUMMARY:a\r\n$lines\r\nEND:VTODO\r\nEND:VCALENDAR\r\n"

    @Test
    fun whatIsNewComesOutOfTheFiles() {
        val files = listOf(
            file("CLASS:CONFIDENTIAL\r\nX-OC-HIDESUBTASKS:1\r\nX-OC-HIDECOMPLETEDSUBTASKS:1\r\nX-APPLE-SORT-ORDER:42"),
            file("BEGIN:VALARM\r\nTRIGGER:-PT5M\r\nEND:VALARM\r\nBEGIN:VALARM\r\nTRIGGER:-PT5M\r\nEND:VALARM"),
            // It was written on this device, and the server does not have it yet.
            null
        )
        val v1 = helper.createDatabase(version = 1)
        for ((index, ics) in files.withIndex()) {
            v1.prepare(
                "INSERT INTO tasks (id, accountId, listId, path, baseIcs, readable, uid, title, notes, priority, " +
                    "status, percent, tags, pinned, reminders, location, url, isPublic, syncStatus, heldUntil) " +
                    "VALUES (?, 'ana', 1, ?, ?, 1, ?, 'written here', '', 0, 'NEEDS_ACTION', 0, '[]', 0, '[]', " +
                    "'', '', 1, 'PENDING', 0)"
            ).use { row ->
                row.bindLong(1, index + 1L)
                if (ics == null) row.bindNull(2) else row.bindText(2, "/$index")
                if (ics == null) row.bindNull(3) else row.bindText(3, ics)
                row.bindText(4, "$index")
                row.step()
            }
        }
        v1.close()

        val v2 = helper.runMigrationsAndValidate(version = 2, migrations = listOf(TASKS_MIGRATION_1_2))

        val rows = mutableListOf<String>()
        val columns = "access, hidesSubtasks, hidesClosedSubtasks, sortOrder, reminders, title, syncStatus"
        v2.prepare("SELECT $columns FROM tasks ORDER BY id").use { row ->
            while (row.step()) {
                val order = if (row.isNull(3)) "-" else row.getLong(3).toString()
                rows += "${row.getText(0)} ${row.getLong(1)} ${row.getLong(2)} $order ${row.getText(4)}"
                assertEquals("written here" to "PENDING", row.getText(5) to row.getText(6))
            }
        }
        v2.close()
        assertEquals(
            listOf("CONFIDENTIAL 1 1 42 []", "PUBLIC 0 0 - [\"TRIGGER:-PT5M\"]", "PUBLIC 0 0 - []"), rows
        )
    }

    private companion object {
        const val FILE = "tasks-migration-test.db"
    }
}
