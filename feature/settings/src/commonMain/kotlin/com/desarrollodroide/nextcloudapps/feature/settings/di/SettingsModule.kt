package com.desarrollodroide.nextcloudapps.feature.settings.di

import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val settingsModule = module {
    viewModel { 
        SettingsViewModel(
            settingsRepository = get(),
            sessionUseCase = get(),
            syncNotesUseCase = get(),
            syncPendingBookmarksUseCase = get(),
            syncPendingOperationsUseCase = get()
        )
    }
}
