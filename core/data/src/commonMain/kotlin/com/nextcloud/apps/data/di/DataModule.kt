package com.nextcloud.apps.data.di

import com.nextcloud.apps.common.di.commonModule
import com.nextcloud.apps.network.di.deckNetworkModule
import com.nextcloud.apps.data.repository.AuthRepository
//import com.nextcloud.apps.data.repository.AuthRepositoryImpl
//import com.nextcloud.apps.data.repository.DeckRepository
//import com.nextcloud.apps.data.repository.DeckRepositoryImpl
import com.nextcloud.apps.network.api.DeckApi
import com.nextcloud.apps.network.api.DeckAttachmentsApi
import com.nextcloud.apps.network.api.DeckCommentsApi
import com.nextcloud.apps.network.api.DeckConfigApi
import com.nextcloud.apps.network.api.DeckSessionApi
import com.russhwolf.settings.Settings
import org.koin.core.qualifier.named
import org.koin.dsl.module

val dataModule = module {
    includes(commonModule, deckNetworkModule)
    
    single<Settings> {
        Settings()
    }
    
//    single<AuthRepository> {
//        AuthRepositoryImpl(
//            authApi = get(),
//            settings = get(),
//            ioDispatcher = get(named("IO"))
//        )
//    }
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
