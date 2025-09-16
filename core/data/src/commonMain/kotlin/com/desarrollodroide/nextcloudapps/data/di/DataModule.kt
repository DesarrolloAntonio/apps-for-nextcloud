package com.desarrollodroide.nextcloudapps.data.di

import com.desarrollodroide.nextcloudapps.common.di.commonModule
import com.desarrollodroide.nextcloudapps.data.database.di.databaseModule
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.SettingsRepositoryImpl
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.authNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.deck.deckNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.bookmarks.bookmarksNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.networkModule
import com.russhwolf.settings.Settings
import org.koin.core.qualifier.named
import org.koin.dsl.module

val dataModule = module {
    includes(
        commonModule, 
        networkModule, 
        authNetworkModule, 
        deckNetworkModule, 
        bookmarksNetworkModule,
        databaseModule
    )
    
    single<Settings> {
        Settings()
    }
    
    single<AuthRepository> {
        AuthRepositoryImpl(
            authApi = get(),
            settings = get(),
            networkSession = get(),
            ioDispatcher = get(named("IO"))
        )
    }
    
    single<SettingsRepository> {
        SettingsRepositoryImpl(
            settings = get()
        )
    }
    
    single<DeckRepository> {
        DeckRepositoryImpl(
            deckApi = get(),
            commentsApi = get(),
            attachmentsApi = get(),
            sessionApi = get(),
            configApi = get(),
            database = get()
        )
    }
    
    single<DeckPreferencesRepository> {
        DeckPreferencesRepositoryImpl(
            settings = get()
        )
    }
    
    single<BookmarksRepository> {
        BookmarksRepositoryImpl(
            bookmarksApi = get()
        )
    }
}
