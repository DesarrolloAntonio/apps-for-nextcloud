package com.desarrollodroide.nextcloudapps.feature.deck.di

import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val deckFeatureModule = module {
    single {
        BoardsListViewModel(
            authRepository = get(),
            createBoardUseCase = get(),
            manageBoardUseCase = get(),
            manageStacksUseCase = get(),
            manageCardsUseCase = get(),
            syncPendingOperationsUseCase = get(),
            preferencesRepository = get(),
            searchUsersUseCase = get()
        )
    }

    single {
        BoardContentViewModel(
            sessionUseCase = get(),
            preferencesUseCase = get(),
            observeBoardsUseCase = get(),
            loadBoardUseCase = get(),
            loadCardImagesUseCase = get(),
            manageCardsUseCase = get(),
            manageStacksUseCase = get(),
            syncPendingOperationsUseCase = get(),
            manageBoardUseCase = get(),
            manageCommentsUseCase = get(),
            manageAttachmentsUseCase = get()
        )
    }

    // `viewModel`, not `factory`: with `factory` every rotation would create another instance and walk ALL the boards
    // again in `init`.
    viewModel {
        UpcomingCardsViewModel(
            getUpcomingCardsUseCase = get(),
            sessionUseCase = get(),
            manageCardsUseCase = get(),
            observeBoardsUseCase = get(),
            settingsRepository = get()
        )
    }
}
