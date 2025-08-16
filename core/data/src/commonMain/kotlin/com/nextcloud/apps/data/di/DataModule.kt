package com.nextcloud.apps.data.di

import com.nextcloud.apps.common.di.commonModule
import com.nextcloud.apps.core.network.di.networkModule
import com.nextcloud.apps.network.di.deckNetworkModule
import com.nextcloud.apps.data.repository.AuthRepository
import com.nextcloud.apps.data.repository.AuthRepositoryImpl
import com.russhwolf.settings.Settings
import org.koin.core.qualifier.named
import org.koin.dsl.module

val dataModule = module {
    includes(commonModule, networkModule, deckNetworkModule, deckDataModule)
    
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
}
