package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.getDatabaseBuilder
import com.desarrollodroide.nextcloudapps.data.database.getRoomDatabase
import org.koin.dsl.module

val databaseModule = module {
    single<DeckDatabase> {
        getRoomDatabase(getDatabaseBuilder())
    }
    
    single { get<DeckDatabase>().boardDao() }
    single { get<DeckDatabase>().stackDao() }
    single { get<DeckDatabase>().cardDao() }
    single { get<DeckDatabase>().labelDao() }
    single { get<DeckDatabase>().aclRuleDao() }
}
