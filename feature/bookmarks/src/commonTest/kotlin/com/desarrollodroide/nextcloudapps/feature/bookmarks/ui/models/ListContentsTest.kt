package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.testBookmark
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.testFolder
import kotlin.test.Test
import kotlin.test.assertEquals

class ListContentsTest {

    private val folders = listOf(testFolder(id = 1, title = "Work"), testFolder(id = 2, title = "Recipes"))
    private val inFolder = BookmarksUiState(selectedFolder = testFolder(id = 9), currentFolderChildren = folders)

    private val BookmarksUiState.cardIds get() = folderCards.map { it.id }

    @Test
    fun `the folders are cards inside a folder and in what is shared and in the trash`() {
        assertEquals(listOf(1, 2), inFolder.cardIds)
        for (filter in listOf(BookmarkFilter.SHARED_WITH_YOU, BookmarkFilter.TRASH)) {
            assertEquals(listOf(1, 2), BookmarksUiState(activeFilter = filter, currentFolderChildren = folders).cardIds)
        }
        assertEquals(emptyList(), BookmarksUiState(currentFolderChildren = folders).cardIds, "the sidebar has them")
    }

    @Test
    fun `with a tag only its bookmarks are listed`() {
        assertEquals(emptyList(), inFolder.copy(selectedTags = setOf("kotlin")).cardIds)
    }

    @Test
    fun `searching narrows the folder cards too`() {
        assertEquals(listOf(2), inFolder.copy(searchQuery = "reci").cardIds)
        assertEquals(listOf(1, 2), inFolder.copy(searchQuery = " ").cardIds)
    }

    @Test
    fun `inside a folder only the tags of its bookmarks are offered`() {
        val state = BookmarksUiState(
            tags = listOf("a", "b", "c"),
            bookmarks = listOf(testBookmark(id = 1, tags = listOf("c", "a")), testBookmark(id = 2, tags = listOf("a")))
        )

        assertEquals(listOf("a", "b", "c"), state.tagsToFilterBy)
        assertEquals(listOf("a", "c"), state.copy(selectedFolder = testFolder()).tagsToFilterBy)
        assertEquals(emptyList(), state.copy(activeFilter = BookmarkFilter.RECENT).tagsToFilterBy)
    }
}
