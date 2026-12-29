package com.desarrollodroide.nextcloudapps.feature.tripbook.di

import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.AddressSearchViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.PlaceFormViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripImportViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripShareViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripbookNotices
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripbookViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val tripbookFeatureModule = module {

    single { TripbookNotices() }

    viewModel {
        TripbookViewModel(
            managePlaces = get(),
            manageTrips = get(),
            syncTripbook = get(),
            online = get(),
            downloads = get(),
            sessionUseCase = get(),
            notices = get(),
            preferences = get()
        )
    }

    viewModel { PlaceFormViewModel(managePlaces = get(), online = get(), sessionUseCase = get()) }

    viewModel {
        TripImportViewModel(online = get(), manageTrips = get(), sessionUseCase = get(), notices = get())
    }

    viewModel { AddressSearchViewModel(online = get()) }

    viewModel { TripShareViewModel(online = get(), sessionUseCase = get()) }
}
