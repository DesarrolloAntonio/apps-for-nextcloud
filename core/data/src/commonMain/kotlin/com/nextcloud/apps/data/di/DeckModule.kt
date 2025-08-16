package com.nextcloud.apps.data.di

import com.nextcloud.apps.data.repository.DeckRepository
import com.nextcloud.apps.data.repository.DeckRepositoryImpl
import com.nextcloud.apps.network.api.NextcloudDeckApi
import com.nextcloud.apps.network.api.NextcloudDeckCommentsApi
import com.nextcloud.apps.network.api.NextcloudDeckAttachmentsApi
import com.nextcloud.apps.network.api.NextcloudDeckSessionApi
import com.nextcloud.apps.network.api.NextcloudDeckConfigApi
import org.koin.dsl.module

val deckDataModule = module {
    // Repository implementation
    single<DeckRepository> { 
        DeckRepositoryImpl(
            deckApi = get<NextcloudDeckApi>(),
            commentsApi = get<NextcloudDeckCommentsApi>(),
            attachmentsApi = get<NextcloudDeckAttachmentsApi>(),
            sessionApi = get<NextcloudDeckSessionApi>(),
            configApi = get<NextcloudDeckConfigApi>()
        )
    }
}
