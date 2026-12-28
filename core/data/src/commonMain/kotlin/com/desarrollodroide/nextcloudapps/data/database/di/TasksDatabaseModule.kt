package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.TasksDatabase
import com.desarrollodroide.nextcloudapps.data.database.openTasksDatabase
import org.koin.dsl.module

val tasksDatabaseModule = module {
    single<TasksDatabase> { openTasksDatabase() }

    single { get<TasksDatabase>().tasksDao() }
}
