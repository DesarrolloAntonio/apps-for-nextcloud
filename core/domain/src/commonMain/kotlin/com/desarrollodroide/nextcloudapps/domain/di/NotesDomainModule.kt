package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.notes.*
import org.koin.dsl.module

val notesDomainModule = module {
    // Notes Use Cases
    factory { GetNotesUseCase(get()) }
    factory { ManageNotesUseCase(get()) }
    factory { SyncNotesUseCase(get()) }
    factory { ResolveNoteConflictUseCase(get()) }
}
