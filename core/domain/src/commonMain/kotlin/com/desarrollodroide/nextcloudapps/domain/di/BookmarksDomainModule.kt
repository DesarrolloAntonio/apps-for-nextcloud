package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.*
import org.koin.dsl.module

val bookmarksDomainModule = module {
    // Bookmarks Use Cases
    factory { GetBookmarksUseCase(get()) }
    factory { ManageBookmarksUseCase(get()) }
    factory { ManageFoldersUseCase(get()) }
    factory { ManageTagsUseCase(get()) }
    factory { ManageSharesUseCase(get()) }
    factory { SyncBookmarksUseCase(get()) }
    factory { SyncPendingBookmarksUseCase(get()) }
}
