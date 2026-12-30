package com.desarrollodroide.nextcloudapps.feature.notes.ui.models

import com.desarrollodroide.nextcloudapps.model.notes.Note

/** How many notes there are behind each filter. */
data class NoteCounts(
    val all: Int = 0,
    val favorites: Int = 0,
    /** The ones without a category. Without a filter of their own they could only be reached through all the notes. */
    val uncategorized: Int = 0,
    /** By the name of the category. */
    val byCategory: Map<String, Int> = emptyMap()
)

/** All the counts of a list of notes at once, instead of going through it again for each category. */
fun countNotes(notes: List<Note>): NoteCounts = NoteCounts(
    all = notes.size,
    favorites = notes.count { it.favorite },
    uncategorized = notes.count { it.category.isBlank() },
    byCategory = notes.filter { it.category.isNotBlank() }.groupingBy { it.category }.eachCount()
)
