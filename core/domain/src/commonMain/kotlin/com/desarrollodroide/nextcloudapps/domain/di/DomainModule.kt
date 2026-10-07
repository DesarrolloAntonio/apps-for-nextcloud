package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.LoginUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.ObservePendingOfflineChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SyncAllPendingChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.SearchUsersUseCase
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
}
