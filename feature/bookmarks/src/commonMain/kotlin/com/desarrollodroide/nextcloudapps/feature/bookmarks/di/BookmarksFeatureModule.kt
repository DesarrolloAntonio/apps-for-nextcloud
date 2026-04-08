package com.desarrollodroide.nextcloudapps.feature.bookmarks.di

import com.desarrollodroide.nextcloudapps.feature.bookmarks.TestBookmarksViewModel
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val bookmarksFeatureModule = module {

    // ViewModels
    viewModel {
        TestBookmarksViewModel(
            getBookmarksUseCase = get(),
            manageBookmarksUseCase = get(),
            manageFoldersUseCase = get(),
            manageTagsUseCase = get()
        )
    }

    viewModel {
        BookmarksViewModel(
            getBookmarksUseCase = get(),
            manageBookmarksUseCase = get(),
            manageFoldersUseCase = get(),
            manageTagsUseCase = get(),
            manageSharesUseCase = get(),
            sessionUseCase = get()
        )
    }
}
