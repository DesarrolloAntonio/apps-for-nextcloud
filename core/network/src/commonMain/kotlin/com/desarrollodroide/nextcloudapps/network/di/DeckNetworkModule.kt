package com.desarrollodroide.nextcloudapps.network.di

import com.desarrollodroide.nextcloudapps.network.api.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.api.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.api.DeckConfigApi
import com.desarrollodroide.nextcloudapps.network.api.DeckImportApi
import com.desarrollodroide.nextcloudapps.network.api.DeckSessionApi
import com.desarrollodroide.nextcloudapps.network.api.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.MutableSessionProvider
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckImportApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckConfigApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckSessionApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorNextcloudAuthApi

import org.koin.dsl.module

val deckNetworkModule = module {
    // Session provider - now mutable
    single<() -> SessionInfo> {
        MutableSessionProvider()
    }
    
    // Main Deck API
    single<DeckApi> {
        KtorDeckApi(
            httpClient = get(),
            sessionProvider = get()
        ) 
    }
    
    // Comments API
    single<DeckCommentsApi> {
        KtorDeckCommentsApi(
            httpClient = get(),
            sessionProvider = get()
        ) 
    }
    
    // Attachments API
    single<DeckAttachmentsApi> {
        KtorDeckAttachmentsApi(
            httpClient = get(),
            sessionProvider = get()
        ) 
    }
    
    // Import API
    single<DeckImportApi> {
        KtorDeckImportApi(
            httpClient = get(),
            sessionProvider = get()
        ) 
    }
    
    // Auth API (no necesita sessionProvider)
    single<NextcloudAuthApi> {
        KtorNextcloudAuthApi(
            httpClient = get()
        ) 
    }
    
    // Session API (no necesita sessionProvider)
    single<DeckSessionApi> {
        KtorDeckSessionApi(
            httpClient = get()
        ) 
    }
    
    // Config API (no necesita sessionProvider)
    single<DeckConfigApi> {
        KtorDeckConfigApi(
            httpClient = get()
        ) 
    }
}
