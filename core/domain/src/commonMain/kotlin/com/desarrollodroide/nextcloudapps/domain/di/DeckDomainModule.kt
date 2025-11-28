package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.deck.CreateBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadCardImagesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ToggleOfflineBoardUseCase
import org.koin.dsl.module

val deckDomainModule = module {
    // Board Use Cases
    factory { CreateBoardUseCase(get()) }
    factory { 
        ManageBoardUseCase(
            boardRepository = get(),
            syncManager = get()
        ) 
    }
    factory {
        LoadBoardUseCase(
            authRepository = get(),
            boardRepository = get(),
            stackRepository = get(),
            preferencesRepository = get()
        )
    }
    factory {
        ToggleOfflineBoardUseCase(
            authRepository = get(),
            preferencesRepository = get(),
            stackRepository = get()
        )
    }
    
    // Stack Use Cases
    factory { ManageStacksUseCase(get()) }
    
    // Card Use Cases
    factory { ManageCardsUseCase(get()) }
    factory {
        LoadCardImagesUseCase(
            authRepository = get(),
            attachmentRepository = get()
        )
    }
    
    // Sync Use Cases
    factory { SyncPendingOperationsUseCase(get()) }
}
