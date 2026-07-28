package com.desarrollodroide.nextcloudapps.feature.notes.di

import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val notesFeatureModule = module {

    viewModel {
        NotesViewModel(
            getNotesUseCase = get(),
            manageNotesUseCase = get(),
            syncNotesUseCase = get(),
            resolveNoteConflictUseCase = get(),
            sessionUseCase = get(),
            settingsRepository = get()
        )
    }
}
