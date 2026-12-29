package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.desarrollodroide.nextcloudapps.data.database.converters.TasksTypeConverters
import com.desarrollodroide.nextcloudapps.data.database.dao.TasksDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TasksAccountEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.fieldsOf
import com.desarrollodroide.nextcloudapps.data.tasks.TaskFields

@Database(
    entities = [TasksAccountEntity::class, TaskListEntity::class, TaskEntity::class],
    // 2: who sees a task, whether it folds the ones inside and its place among the others. Migration:
    // `TASKS_MIGRATION_1_2`.
    version = 2,
    exportSchema = true
)
@ConstructedBy(TasksDatabaseConstructor::class)
@TypeConverters(TasksTypeConverters::class)
abstract class TasksDatabase : RoomDatabase() {
    abstract fun tasksDao(): TasksDao
}

@Suppress("KotlinNoActualForExpect")
expect object TasksDatabaseConstructor : RoomDatabaseConstructor<TasksDatabase> {
    override fun initialize(): TasksDatabase
}

fun openTasksDatabase(): TasksDatabase =
    databaseBuilder<TasksDatabase>("tasks_database.db").open(TASKS_MIGRATION_1_2)

/**
 * What is new in the columns is already in the files, and it has to come from them: a column that does not say the same
 * as its file is a change of the user, which would go to the server.
 */
val TASKS_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `tasks` ADD COLUMN `access` TEXT NOT NULL DEFAULT 'PUBLIC'")
        connection.execSQL("ALTER TABLE `tasks` ADD COLUMN `hidesSubtasks` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `tasks` ADD COLUMN `hidesClosedSubtasks` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `tasks` ADD COLUMN `sortOrder` INTEGER")
        connection.execSQL("ALTER TABLE `tasks` DROP COLUMN `isPublic`")
        val found = mutableListOf<Pair<Long, TaskFields>>()
        connection.prepare("SELECT `id`, `baseIcs` FROM `tasks` WHERE `baseIcs` IS NOT NULL").use { rows ->
            while (rows.step()) fieldsOf(rows.getText(1))?.let { found += rows.getLong(0) to it }
        }
        val update = "UPDATE `tasks` SET `access` = ?, `hidesSubtasks` = ?, `hidesClosedSubtasks` = ?, " +
            "`sortOrder` = ?, `reminders` = ? WHERE `id` = ?"
        connection.prepare(update).use { row ->
            for ((id, fields) in found) {
                row.bindText(1, fields.access.name)
                row.bindLong(2, if (fields.hidesSubtasks) 1 else 0)
                row.bindLong(3, if (fields.hidesClosedSubtasks) 1 else 0)
                fields.order?.let { row.bindLong(4, it) } ?: row.bindNull(4)
                row.bindText(5, TasksTypeConverters().fromTexts(fields.reminders))
                row.bindLong(6, id)
                row.step()
                row.reset()
            }
        }
    }
}
