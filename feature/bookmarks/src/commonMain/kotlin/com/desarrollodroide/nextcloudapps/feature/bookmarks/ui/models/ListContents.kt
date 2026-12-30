package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

/**
 * The folders that go as cards before the bookmarks.
 *
 * In what is shared and in the trash the folders are part of the content, and they are not in the sidebar. Inside a
 * folder, they are the ones in it. At the root there are none: the sidebar has them, and the list includes what they
 * hold.
 *
 * Searching narrows them too: the ones that do not match would cover the bookmarks that do.
 */
val BookmarksUiState.folderCards: List<Folder>
    get() {
        val hasCards = when (activeFilter) {
            BookmarkFilter.SHARED_WITH_YOU, BookmarkFilter.TRASH -> true
            BookmarkFilter.ALL -> selectedFolder != null && selectedTags.isEmpty()
            else -> false
        }
        return when {
            !hasCards -> emptyList()
            searchQuery.isBlank() -> currentFolderChildren
            else -> currentFolderChildren.filter { it.title.contains(searchQuery, ignoreCase = true) }
        }
    }

/** The tags that can be ticked above the list. Inside a folder, only the ones of its bookmarks. */
val BookmarksUiState.tagsToFilterBy: List<String>
    get() = when {
        activeFilter != BookmarkFilter.ALL -> emptyList()
        selectedFolder != null -> bookmarks.flatMap { it.tags }.distinct().sorted()
        else -> tags
    }
