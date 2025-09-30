package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.deck.CreateBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
import org.koin.dsl.module

val deckDomainModule = module {
    // Domain Services
    // Board Use Cases
    factory { CreateBoardUseCase(get()) }
    factory { 
        ManageBoardUseCase(
            boardRepository = get(),
            syncManager = get()
        ) 
    }
    
    // Stack Use Cases
    factory { ManageStacksUseCase(get()) }
    
    // Card Use Cases
    factory { ManageCardsUseCase(get()) }
    
    // Sync Use Cases
    factory { SyncPendingOperationsUseCase(get()) }

}
