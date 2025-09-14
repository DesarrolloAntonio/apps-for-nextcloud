package com.desarrollodroide.nextcloudapps.feature.bookmarks.di

import com.desarrollodroide.nextcloudapps.feature.bookmarks.TestBookmarksViewModel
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
    
    // Add more ViewModels here as they are created
    // Example:
    // viewModel {
    //     BookmarksListViewModel(
    //         getBookmarksUseCase = get(),
    //         manageBookmarksUseCase = get()
    //     )
    // }
    
    // viewModel {
    //     BookmarkDetailViewModel(
    //         getBookmarksUseCase = get(),
    //         manageBookmarksUseCase = get()
    //     )
    // }
    
    // viewModel {
    //     FoldersViewModel(
    //         manageFoldersUseCase = get()
    //     )
    // }
    
    // viewModel {
    //     TagsViewModel(
    //         manageTagsUseCase = get()
    //     )
    // }
}
