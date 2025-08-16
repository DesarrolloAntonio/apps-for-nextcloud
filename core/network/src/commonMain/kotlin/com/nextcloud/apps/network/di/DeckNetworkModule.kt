package com.nextcloud.apps.network.di

import com.nextcloud.apps.network.api.*
import org.koin.dsl.module

val deckNetworkModule = module {
    // API instances
    single { NextcloudDeckApi(get()) }
    single { NextcloudDeckCommentsApi(get()) }
    single { NextcloudDeckAttachmentsApi(get()) }
    single { NextcloudDeckSessionApi(get()) }
    single { NextcloudDeckConfigApi(get()) }
}
