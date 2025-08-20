package com.desarrollodroide.nextcloudapps.data.di

import com.desarrollodroide.nextcloudapps.common.di.commonModule
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.SettingsRepository
import com.desarrollodroide.nextcloudapps.data.repository.SettingsRepositoryImpl
import com.desarrollodroide.nextcloudapps.network.di.authNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.deckNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.networkModule
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.russhwolf.settings.Settings
import kotlinx.coroutines.runBlocking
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
            ioDispatcher = get(named("IO"))
        )
    }
    
    single<SettingsRepository> {
        SettingsRepositoryImpl(
            settings = get()
        )
    }
    
    // Override the session provider with real implementation
    single<() -> SessionInfo>(named("deckSessionProvider")) {
        val authRepository = get<AuthRepository>()
        return@single {
            runBlocking {
                val account = authRepository.getActiveAccount()
                requireNotNull(account) { "No active session" }
                SessionInfo(
                    baseUrl = account.serverUrl,
                    username = account.username,
                    appPassword = account.appPassword
                )
            }
        }
    }
}
