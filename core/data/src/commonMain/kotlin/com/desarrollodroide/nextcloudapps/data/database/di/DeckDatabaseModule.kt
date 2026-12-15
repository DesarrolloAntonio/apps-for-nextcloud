package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.openDeckDatabase
import org.koin.dsl.module

val deckDatabaseModule = module {
    single<DeckDatabase> { openDeckDatabase() }
    
    single { get<DeckDatabase>().boardDao() }
    single { get<DeckDatabase>().stackDao() }
    single { get<DeckDatabase>().cardDao() }
    single { get<DeckDatabase>().labelDao() }
    single { get<DeckDatabase>().aclRuleDao() }
}
