package com.nextcloud.apps.data.di

import com.nextcloud.apps.core.common.di.CommonModule
import com.nextcloud.apps.core.network.di.networkModule
import com.nextcloud.apps.data.AuthRepository
import com.nextcloud.apps.data.AuthRepositoryImpl
import com.russhwolf.settings.Settings
import org.koin.core.qualifier.named
import org.koin.dsl.module

val dataModule = module {
    includes(CommonModule, networkModule)
    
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
