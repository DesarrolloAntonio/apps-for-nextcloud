package com.desarrollodroide.nextcloudapps.feature.deck.di

import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val deckFeatureModule = module {
    viewModel { 
        DeckViewModel(
            deckRepository = get(),
            authRepository = get()
        ) 
    }
}
