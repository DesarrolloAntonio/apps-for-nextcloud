package com.nextcloud.apps.network.di

import com.nextcloud.apps.network.api.DeckApi
import com.nextcloud.apps.network.api.DeckAttachmentsApi
import com.nextcloud.apps.network.api.DeckCommentsApi
import com.nextcloud.apps.network.api.DeckConfigApi
import com.nextcloud.apps.network.api.DeckImportApi
import com.nextcloud.apps.network.api.DeckSessionApi
import com.nextcloud.apps.network.api.NextcloudAuthApi
import com.nextcloud.apps.network.ktor.MutableSessionProvider
import com.nextcloud.apps.network.ktor.SessionInfo
import com.nextcloud.apps.network.ktor.api.KtorDeckApi
import com.nextcloud.apps.network.ktor.api.KtorDeckAttachmentsApi
import com.nextcloud.apps.network.ktor.api.KtorDeckCommentsApi
import com.nextcloud.apps.network.ktor.api.KtorDeckConfigApi
import com.nextcloud.apps.network.ktor.api.KtorDeckImportApi
import com.nextcloud.apps.network.ktor.api.KtorDeckSessionApi
import com.nextcloud.apps.network.ktor.api.KtorNextcloudAuthApi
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
