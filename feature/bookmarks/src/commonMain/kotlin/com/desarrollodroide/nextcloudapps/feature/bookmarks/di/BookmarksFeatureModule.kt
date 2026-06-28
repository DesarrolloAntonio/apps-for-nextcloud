package com.desarrollodroide.nextcloudapps.feature.bookmarks.di

import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val bookmarksFeatureModule = module {

    // ViewModels
    viewModel {
        BookmarksViewModel(
            getBookmarksUseCase = get(),
            manageBookmarksUseCase = get(),
            manageFoldersUseCase = get(),
            manageTagsUseCase = get(),
            manageSharesUseCase = get(),
            syncPendingBookmarksUseCase = get(),
            sessionUseCase = get()
        )
    }
}
