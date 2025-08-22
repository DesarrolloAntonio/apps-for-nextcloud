package com.desarrollodroide.nextcloudapps.feature.home.di

import com.desarrollodroide.nextcloudapps.feature.home.viewmodel.ProfileViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val homeModule = module {
    viewModel { ProfileViewModel(get()) }
}
