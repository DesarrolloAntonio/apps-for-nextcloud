package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.CospendDatabase
import com.desarrollodroide.nextcloudapps.data.database.openCospendDatabase
import org.koin.dsl.module

val cospendDatabaseModule = module {
    single<CospendDatabase> { openCospendDatabase() }
}
