package com.nextcloud.apps.deck.di

import com.nextcloud.apps.deck.viewmodel.DeckBoardsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val deckFeatureModule = module {
    viewModel { DeckBoardsViewModel(get(), get(), get()) }
}
