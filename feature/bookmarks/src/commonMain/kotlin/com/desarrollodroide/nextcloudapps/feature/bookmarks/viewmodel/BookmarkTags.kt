package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageTagsUseCase
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.because

/** The tags of the sidebar. Changing one changes the bookmarks that have it, so [reloadBookmarks] runs after it. */
internal class BookmarkTags(
    private val screen: BookmarksScreen,
    private val manageTags: ManageTagsUseCase,
    private val reloadBookmarks: () -> Unit
) {
    /** If it fails, the ones there were stay. */
    fun load() = screen.launch { account ->
        manageTags.getTags(account).onSuccess { tags -> screen.update { it.copy(tags = tags) } }
    }

    fun rename(oldTag: String, newTag: String) = screen.launch { account ->
        manageTags.renameTag(account, oldTag, newTag)
            .onSuccess {
                screen.update { state ->
                    val selected = state.selectedTags.map { if (it == oldTag) newTag else it }.toSet()
                    state.copy(editingTag = null, selectedTags = selected)
                }
                load()
                reloadBookmarks()
                screen.tell(UiMessage.TAG_RENAMED)
            }
            .onFailure { screen.tell(UiMessage.TAG_NOT_RENAMED.because(it)) }
    }

    fun delete(tag: String) = screen.launch { account ->
        manageTags.deleteTag(account, tag)
            .onSuccess {
                screen.update { it.copy(selectedTags = it.selectedTags - tag) }
                load()
                reloadBookmarks()
                screen.tell(UiMessage.TAG_DELETED)
            }
            .onFailure { screen.tell(UiMessage.TAG_NOT_DELETED.because(it)) }
    }
}
