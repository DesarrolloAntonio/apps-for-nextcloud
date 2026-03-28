package com.desarrollodroide.nextcloudapps.feature.maps.di

import com.desarrollodroide.nextcloudapps.feature.maps.viewmodel.MapsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val mapsFeatureModule = module {
    viewModel {
        MapsViewModel(
            getFavoritesUseCase = get(),
            manageFavoritesUseCase = get(),
            sessionUseCase = get()
        )
    }
}
