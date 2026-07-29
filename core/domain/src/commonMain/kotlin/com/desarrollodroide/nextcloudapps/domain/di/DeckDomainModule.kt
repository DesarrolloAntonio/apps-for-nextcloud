package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.deck.CreateBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.DeckPreferencesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.GetUpcomingCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadCardImagesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageAttachmentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCommentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ToggleOfflineBoardUseCase
import org.koin.dsl.module

val deckDomainModule = module {
    // Board Use Cases
    factory { CreateBoardUseCase(get()) }
    factory {
        ManageBoardUseCase(
            boardRepository = get(),
            cardRepository = get(),
            syncManager = get(),
            preferencesRepository = get()
        )
    }
    factory {
        LoadBoardUseCase(
            authRepository = get(),
            preferencesRepository = get(),
            stackRepository = get()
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
    factory { GetUpcomingCardsUseCase(get()) }
    factory {
        LoadCardImagesUseCase(
            authRepository = get(),
            attachmentRepository = get()
        )
    }

    // Comments Use Cases
    factory { ManageCommentsUseCase(get()) }

    // Attachments Use Cases
    factory { ManageAttachmentsUseCase(get()) }
    
    // Sync Use Cases
    factory {
        SyncPendingOperationsUseCase(
            syncManager = get(),
            stackRepository = get(),
            cardRepository = get(),
            boardRepository = get(),
            commentRepository = get()
        )
    }

    // Preferences Use Cases
    factory { DeckPreferencesUseCase(get()) }

    // Observe Use Cases
    factory {
        ObserveBoardsUseCase(
            authRepository = get(),
            boardRepository = get(),
            stackRepository = get()
        )
    }
}
