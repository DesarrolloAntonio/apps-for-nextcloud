package com.desarrollodroide.nextcloudapps.feature.tasks.di

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TasksViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val tasksFeatureModule = module {

    viewModel {
        TasksViewModel(
            getTasksUseCase = get(),
            syncTasksUseCase = get(),
            manageTaskListsUseCase = get(),
            manageTasksUseCase = get(),
            getAccount = get<SessionUseCase>()::getCurrentSession,
            preferences = get()
        )
    }

    viewModel {
        TaskListsViewModel(
            manageTaskListsUseCase = get(),
            syncTasksUseCase = get(),
            getAccount = get<SessionUseCase>()::getCurrentSession
        )
    }
}
