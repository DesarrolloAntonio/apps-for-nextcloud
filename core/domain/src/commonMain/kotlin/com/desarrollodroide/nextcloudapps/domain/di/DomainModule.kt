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
        mapsDomainModule,
        notesDomainModule
    )
    
    factory {
        LoginUseCase(
            authRepository = get()
        )
    }
    
    factory {
        SessionUseCase(
            authRepository = get(),
            boardRepository = get(),
            newsRepository = get(),
            notesRepository = get(),
            bookmarksRepository = get(),
            stackRepository = get(),
            networkSession = get()
        )
    }
    
    factory {
        SearchUsersUseCase(
            userRepository = get()
        )
    }

    factory {
        SyncAllPendingChangesUseCase(
            authRepository = get(),
            observePendingChanges = get(),
            deckSyncManager = get(),
            notesSyncManager = get(),
            bookmarksSyncManager = get(),
            newsSyncManager = get()
        )
    }

    factory {
        ObservePendingOfflineChangesUseCase(
            deckSyncManager = get(),
            notesSyncManager = get(),
            bookmarksSyncManager = get(),
            newsSyncManager = get()
        )
    }

    // La extensión de compartir de iOS: ver usecase/share/ShareExtensionContract.kt.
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
