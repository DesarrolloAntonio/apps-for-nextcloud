package com.desarrollodroide.nextcloudapps.feature.deck.di

import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel
import org.koin.dsl.module

val deckFeatureModule = module {
    // Use single instead of viewModel to ensure true singleton behavior across all screens
    single { 
        DeckViewModel(
            deckRepository = get(),
            authRepository = get()
        ) 
    }
}