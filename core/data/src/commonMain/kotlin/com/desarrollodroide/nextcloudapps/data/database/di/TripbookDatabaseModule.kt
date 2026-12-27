package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.TripbookDatabase
import com.desarrollodroide.nextcloudapps.data.database.openTripbookDatabase
import org.koin.dsl.module

val tripbookDatabaseModule = module {
    single<TripbookDatabase> { openTripbookDatabase() }

    single { get<TripbookDatabase>().tripbookDao() }
}
