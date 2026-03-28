package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.maps.*
import org.koin.dsl.module

val mapsDomainModule = module {
    factory { GetFavoritesUseCase(get()) }
    factory { ManageFavoritesUseCase(get()) }
}
