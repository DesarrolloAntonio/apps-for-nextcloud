package com.desarrollodroide.nextcloudapps.feature.deck.di

import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val deckFeatureModule = module {
    // BoardsListViewModel as singleton - shared between board list and board details
    single {
        BoardsListViewModel(
            authRepository = get(),
            createBoardUseCase = get(),
            manageBoardUseCase = get(),
            manageStacksUseCase = get(),
            manageCardsUseCase = get(),
            syncPendingOperationsUseCase = get(),
            preferencesRepository = get()
        )
    }

    // BoardContentViewModel for managing a single board
    viewModel {
        BoardContentViewModel(
            preferencesRepository = get(),
            boardRepository = get(),
            stackRepository = get(),
            cardRepository = get(),
            authRepository = get(),
            loadBoardUseCase = get(),
            toggleOfflineBoardUseCase = get(),
            loadCardImagesUseCase = get(),
            manageCardsUseCase = get(),
            manageStacksUseCase = get(),
            syncPendingOperationsUseCase = get()
        )
    }
}
