package com.desarrollodroide.nextcloudapps.feature.cospend.di

import com.desarrollodroide.nextcloudapps.feature.cospend.viewmodel.BillFormViewModel
import com.desarrollodroide.nextcloudapps.feature.cospend.viewmodel.CospendViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val cospendFeatureModule = module {

    viewModel { CospendViewModel(manageBills = get(), syncCospend = get(), sessionUseCase = get()) }

    viewModel { BillFormViewModel(manageBills = get(), sessionUseCase = get()) }
}
