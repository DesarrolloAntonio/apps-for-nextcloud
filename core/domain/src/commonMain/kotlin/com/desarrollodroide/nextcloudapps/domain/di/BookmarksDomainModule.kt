package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksOfflineModule
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.*
import org.koin.core.qualifier.named
import org.koin.dsl.module

val bookmarksDomainModule = module {
    factory<OfflineModule>(named("bookmarks")) { BookmarksOfflineModule(get(), get()) }

    // Bookmarks Use Cases
    factory { GetBookmarksUseCase(get()) }
    factory { ManageBookmarksUseCase(get()) }
    factory { ManageFoldersUseCase(get()) }
    factory { ManageTagsUseCase(get()) }
    factory { ManageSharesUseCase(get()) }
    factory { SyncPendingBookmarksUseCase(get()) }
}
