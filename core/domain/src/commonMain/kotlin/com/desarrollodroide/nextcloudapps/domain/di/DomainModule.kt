package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.LoginUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.ObservePendingOfflineChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SyncAllPendingChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.SearchUsersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.share.ExportShareDestinationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.share.ImportSharedItemsUseCase
import org.koin.dsl.module

val nextcloudDomainModule = module {
    includes(
        deckDomainModule,
        bookmarksDomainModule,
        newsDomainModule,
        notesDomainModule,
        tripbookDomainModule,
        tasksDomainModule,
        cospendDomainModule
    )
    
    factory {
        LoginUseCase(
            authRepository = get()
        )
    }
    
    factory {
        SessionUseCase(
            authRepository = get(),
            offlineModules = getAll(),
            platformData = get()
        )
    }
    
    factory {
        SearchUsersUseCase(
            userRepository = get()
        )
    }

    factory { SyncAllPendingChangesUseCase(authRepository = get(), offlineModules = getAll()) }

    factory { ObservePendingOfflineChangesUseCase(offlineModules = getAll()) }

    // The iOS share extension: see usecase/share/ShareExtensionContract.kt.
    factory {
        ExportShareDestinationsUseCase(
            authRepository = get(),
            observeBoards = get(),
            getNotes = get(),
            manageFolders = get()
        )
    }

    factory {
        ImportSharedItemsUseCase(
            authRepository = get(),
            observeBoards = get(),
            manageCards = get(),
            getNotes = get(),
            manageNotes = get(),
            manageBookmarks = get()
        )
    }
}
