package com.desarrollodroide.nextcloudapps.feature.deck.di

import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val deckFeatureModule = module {
    // DeckViewModel as singleton - shared between board list and board details
    single { 
        DeckViewModel(
            deckRepository = get(),
            authRepository = get()
        ) 
    }
    
    // BoardViewModel for managing a single board
    viewModel {
        BoardViewModel(
            deckRepository = get(),
            authRepository = get(),
            preferencesRepository = get()
        )
    }
}
