package com.nextcloud.apps.di

//import com.nextcloud.apps.bookmarks.di.bookmarksModule
import coil3.annotation.ExperimentalCoilApi
import coil3.network.CacheStrategy
import coil3.network.NetworkFetcher
import coil3.network.ktor3.asNetworkClient
import com.nextcloud.apps.data.di.dataModule
import io.ktor.client.HttpClient
//import com.nextcloud.apps.domain.di.domainModule
//import com.nextcloud.apps.network.di.networkModule
//import com.nextcloud.apps.notes.di.notesModule
//import com.nextcloud.apps.deck.di.deckModule
import org.koin.dsl.module

/**
 * Main application module that coordinates all feature modules
 * Following AdventureLog-Client architecture pattern
 */
@OptIn(ExperimentalCoilApi::class)
val appModule = module {

    
    // Include feature modules
    includes(
//        bookmarksModule,
//        notesModule,
//        deckModule
    )

    single {
        NetworkFetcher.Factory(
            networkClient = { get<HttpClient>().asNetworkClient() },
            cacheStrategy = { CacheStrategy.DEFAULT },
        )
    }
    
    // App-level dependencies can be added here
}

/**
 * List of all Koin modules for the application
 */
fun appModules() = listOf(
    appModule,
 //   networkModule,
    dataModule,
//    domainModule,
//    bookmarksModule,
//    notesModule,
//    deckModule
)
