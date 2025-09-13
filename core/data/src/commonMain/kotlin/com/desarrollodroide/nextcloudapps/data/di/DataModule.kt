package com.desarrollodroide.nextcloudapps.data.di

import com.desarrollodroide.nextcloudapps.common.di.commonModule
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.DeckRepository
import com.desarrollodroide.nextcloudapps.data.repository.DeckRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.SettingsRepository
import com.desarrollodroide.nextcloudapps.data.repository.SettingsRepositoryImpl
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.authNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.deck.deckNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.networkModule
import com.russhwolf.settings.Settings
import org.koin.core.qualifier.named
import org.koin.dsl.module

val dataModule = module {
    includes(commonModule, networkModule, authNetworkModule, deckNetworkModule)
    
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
            configApi = get()
        )
    }
}
