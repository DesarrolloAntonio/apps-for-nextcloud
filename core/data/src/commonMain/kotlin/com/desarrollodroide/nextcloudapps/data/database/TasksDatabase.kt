package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import com.desarrollodroide.nextcloudapps.data.database.converters.TasksTypeConverters
import com.desarrollodroide.nextcloudapps.data.database.dao.TasksDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TasksAccountEntity

@Database(
    entities = [TasksAccountEntity::class, TaskListEntity::class, TaskEntity::class],
    version = 1,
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

fun openTasksDatabase(): TasksDatabase = databaseBuilder<TasksDatabase>("tasks_database.db").open()
