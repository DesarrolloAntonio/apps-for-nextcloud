package com.desarrollodroide.nextcloudapps.data.di

import com.desarrollodroide.nextcloudapps.common.di.commonModule
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepositoryImpl
import com.desarrollodroide.nextcloudapps.network.di.deckNetworkModule
//import com.desarrollodroide.nextcloudapps.data.repository.AuthRepositoryImpl
//import com.desarrollodroide.nextcloudapps.data.repository.DeckRepository
//import com.desarrollodroide.nextcloudapps.data.repository.DeckRepositoryImpl
import com.russhwolf.settings.Settings
import org.koin.core.qualifier.named
import org.koin.dsl.module

val dataModule = module {
    includes(commonModule, deckNetworkModule)
    
    single<Settings> {
        Settings()
    }
    
    single<AuthRepository> {
        AuthRepositoryImpl(
            authApi = get(),
            settings = get(),
            ioDispatcher = get(named("IO"))
        )
    }
//
//    single<DeckRepository> {
//        DeckRepositoryImpl(
//            deckApi = get<DeckApi>(),
//            commentsApi = get<DeckCommentsApi>(),
//            attachmentsApi = get<DeckAttachmentsApi>(),
//            sessionApi = get<DeckSessionApi>(),
//            configApi = get<DeckConfigApi>(),
//            sessionProvider = get()
//        )
//    }
//
//    single<BookmarksRepository> {
//        BookmarksRepositoryImpl(
//            bookmarksApi = get()
//        )
//    }
//
//    single<NotesRepository> {
//        NotesRepositoryImpl(
//            notesApi = get()
//        )
//    }
//
//    single<DeckRepository> {
//        DeckRepositoryImpl(
//            deckApi = get(),
//            deckCommentsApi = get(),
//            deckAttachmentsApi = get(),
//            deckSessionApi = get(),
//            deckConfigApi = get()
//        )
//    }
}
