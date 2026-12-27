package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class NoteFilterKeyTest {

    private val fixed = listOf(NoteFilterKey.ALL, NoteFilterKey.FAVORITES, NoteFilterKey.UNCATEGORIZED)

    /** A lazy list with two equal keys closes the app. */
    @Test
    fun `a category called like a fixed filter has a key of its own`() {
        val categories = listOf("all", "favorites", "uncategorized", "category_all", "Work")
        val keys = fixed + categories.map(NoteFilterKey::of)

        assertEquals(keys.distinct(), keys)
    }
}
