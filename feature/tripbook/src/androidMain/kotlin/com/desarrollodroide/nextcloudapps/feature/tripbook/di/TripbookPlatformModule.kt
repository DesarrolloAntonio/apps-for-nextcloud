package com.desarrollodroide.nextcloudapps.feature.tripbook.di

import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.OfflineMaps
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.MapLibreOfflineMaps
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/** What Tripbook takes from Android. */
val tripbookPlatformModule = module {
    single<OfflineMaps> { MapLibreOfflineMaps(androidContext()) }
}
