package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.domain.sync.TripbookOfflineModule
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.DownloadTripsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.ManagePlacesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.ManageTripsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.SyncTripbookUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookOnlineUseCase
import org.koin.core.qualifier.named
import org.koin.dsl.module

val tripbookDomainModule = module {
    factory<OfflineModule>(named("tripbook")) { TripbookOfflineModule(get(), get()) }

    factory { ManagePlacesUseCase(get()) }
    factory { ManageTripsUseCase(get()) }
    factory { SyncTripbookUseCase(get()) }
    factory { TripbookOnlineUseCase(get()) }
    factory { DownloadTripsUseCase(get()) }
}
