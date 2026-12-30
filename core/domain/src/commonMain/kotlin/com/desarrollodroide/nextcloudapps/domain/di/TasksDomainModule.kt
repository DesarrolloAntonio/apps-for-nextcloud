package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.domain.sync.TasksOfflineModule
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.GetTasksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.ManageTaskListsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.ManageTasksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.SyncTasksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.TasksPreferencesUseCase
import org.koin.core.qualifier.named
import org.koin.dsl.module

val tasksDomainModule = module {
    factory<OfflineModule>(named("tasks")) { TasksOfflineModule(get()) }

    factory { GetTasksUseCase(get()) }
    factory { SyncTasksUseCase(get()) }
    factory { ManageTaskListsUseCase(get()) }
    factory { TasksPreferencesUseCase(get()) }
    factory { ManageTasksUseCase(get()) }
}
