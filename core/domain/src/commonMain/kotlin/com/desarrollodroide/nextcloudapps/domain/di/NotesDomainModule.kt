package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.sync.NotesOfflineModule
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.*
import org.koin.core.qualifier.named
import org.koin.dsl.module

val notesDomainModule = module {
    factory<OfflineModule>(named("notes")) { NotesOfflineModule(get(), get()) }

    // Notes Use Cases
    factory { GetNotesUseCase(get()) }
    factory { ManageNotesUseCase(get()) }
    factory { SyncNotesUseCase(get()) }
    factory { ResolveNoteConflictUseCase(get()) }
}
